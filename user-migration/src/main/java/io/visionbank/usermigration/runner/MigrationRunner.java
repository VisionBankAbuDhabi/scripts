package io.visionbank.usermigration.runner;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.db.DryRunCsvSink;
import io.visionbank.usermigration.db.SafetyPreflight;
import io.visionbank.usermigration.steps.MigrationStep;
import io.visionbank.usermigration.steps.StepContext;
import io.visionbank.usermigration.steps.StepOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Main flow. With no {@code --steps} it shows an interactive menu:
 * <pre>
 *   1) check the source DB connection     2) check the destination DB connections
 *   3) dry run (nothing written; rows exported as CSV)     4) actual run
 * </pre>
 * Options 3 and 4 ask which steps to run and for the input files those steps need.
 * With {@code --steps=all|1,3} (optionally {@code --dry-run}, {@code --dry-run-dir=<folder>}) it runs those steps
 * without the menu; {@code --check-connections} only checks the connections.
 * <p>
 * Before ANY run (menu or command line) the connections are checked and the login-privilege preflight is
 * verified; nothing starts if the connection check fails, or (actual run only) if a login is over-privileged. Steps run in order and stop at the first failure.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class MigrationRunner implements ApplicationRunner {

    private final List<MigrationStep> steps;
    private final List<DestinationDb> destinations;
    private final ConnectionCheck connections;
    private final SafetyPreflight safety;
    private final Prompter prompter;

    /** {@code destinations} receives every DestinationDb bean (entitlements and identity). */
    public MigrationRunner(List<MigrationStep> steps, List<DestinationDb> destinations, ConnectionCheck connections,
                           SafetyPreflight safety, Prompter prompter) {
        this.steps = steps.stream().sorted(Comparator.comparingInt(MigrationStep::order)).toList();
        this.destinations = destinations;
        this.connections = connections;
        this.safety = safety;
        this.prompter = prompter;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (args.containsOption("check-connections")) {
            if (!connections.checkAll(true)) {
                throw new IllegalStateException("Connection check failed.");
            }
            return;
        }
        List<String> option = args.getOptionValues("steps");
        if (option != null && !option.isEmpty()) {
            execute(parseSelection(option), args.containsOption("dry-run"), args);
            return;
        }
        menu(args);
    }

    // ---- menu --------------------------------------------------------------------------------------------

    private void menu(ApplicationArguments args) {
        while (true) {
            System.out.println("""

                    ===== User migration =====
                     1) Check DB connection: source (legacy MSSQL)
                     2) Check DB connection: destination (entitlements + identity)
                     3) Dry run (writes nothing, exports the rows as CSV files for review)
                     4) Actual run (writes to the destination databases)
                     0) Exit""");
            String choice = prompter.ask("Choose an option: ");
            if (choice == null) {
                System.out.println("No input, exiting.");
                return;
            }
            try {
                switch (choice.toLowerCase(Locale.ROOT)) {
                    case "1" -> connections.checkSource();
                    case "2" -> connections.checkDestinations(true);
                    case "3" -> guidedRun(true, args);
                    case "4" -> actualRun(args);
                    case "0", "q", "quit", "exit" -> {
                        return;
                    }
                    default -> System.out.println("Please enter 0, 1, 2, 3 or 4.");
                }
            } catch (RuntimeException e) {
                System.out.println("\nStopped: " + describe(e));
                System.out.println("Nothing further was run. You can fix the problem and choose again.");
            }
        }
    }

    /** Dry run: asks which steps to run and for their input files, then runs. Nothing is written. */
    private void guidedRun(boolean dryRun, ApplicationArguments args) {
        System.out.println("\nSteps:");
        steps.forEach(s -> System.out.println("  " + s.order() + ". " + s.title() + (s.implemented() ? "" : " (not built yet)")));
        String answer = prompter.ask("Steps to run, e.g. 2,5 or all [all]: ");
        if (answer == null) {
            return;
        }
        Set<Integer> selected = parseSelection(List.of(answer.isBlank() ? "all" : answer));

        Map<String, String> extra = new LinkedHashMap<>();
        for (MigrationStep step : steps) {
            if (selected.contains(step.order()) && step.implemented() && !collectOptions(step, args, extra)) {
                return;
            }
        }
        execute(selected, dryRun, withOptions(args, extra));
    }

    /**
     * Actual run: the steps are sub-options, done strictly in order. A step can only be started once every
     * earlier (built) step has completed in this session. A finished step may be re-run (steps are idempotent).
     */
    private void actualRun(ApplicationArguments args) {
        Set<Integer> done = new HashSet<>();
        while (true) {
            Integer next = steps.stream().filter(s -> s.implemented() && !done.contains(s.order()))
                    .map(MigrationStep::order).findFirst().orElse(null);
            System.out.println("\n===== Actual run: writes to the destination databases =====");
            for (MigrationStep s : steps) {
                String state = !s.implemented() ? "not built yet"
                        : done.contains(s.order()) ? "done"
                        : s.order() == next ? "NEXT" : "locked (finish earlier steps first)";
                System.out.println(" " + s.order() + ") " + s.title() + "  [" + state + "]");
            }
            System.out.println(" 0) Back");
            if (next == null) {
                System.out.println("All built steps are done.");
            }
            String choice = prompter.ask("Choose a step: ");
            if (choice == null || choice.equals("0") || choice.equalsIgnoreCase("back")) {
                return;
            }
            MigrationStep step = steps.stream().filter(s -> String.valueOf(s.order()).equals(choice)).findFirst().orElse(null);
            if (step == null) {
                System.out.println("Please enter one of the step numbers shown, or 0.");
                continue;
            }
            if (!step.implemented()) {
                System.out.println("Step " + step.order() + " is not built yet.");
                continue;
            }
            if (!done.contains(step.order()) && next != null && step.order() != next) {
                System.out.println("Step " + step.order() + " is locked. Step " + next + " has to be completed first.");
                continue;
            }
            try {
                Map<String, String> extra = new LinkedHashMap<>();
                if (!collectOptions(step, args, extra)) {
                    continue;
                }
                System.out.println("\nACTUAL RUN of step " + step.order() + " (" + step.title()
                        + "): this WRITES to the entitlements and identity databases.");
                String yes = prompter.ask("Type 'yes' to continue, anything else cancels: ");
                if (yes == null || !yes.equalsIgnoreCase("yes")) {
                    System.out.println("Cancelled, nothing was run.");
                    continue;
                }
                execute(Set.of(step.order()), false, withOptions(args, extra));
                done.add(step.order());
            } catch (RuntimeException e) {
                System.out.println("\nStopped: " + describe(e));
                System.out.println("Step " + step.order() + " is not marked done. Fix the problem and choose it again.");
            }
        }
    }

    /** Input files always live in the source-of-truth/ folder. */
    private static final Path SOURCE_OF_TRUTH = Path.of("source-of-truth");

    /**
     * Finds the step's input files in source-of-truth/ (by fixed name, .csv or .xlsx) and asks the user to confirm them.
     * Returns false if the user should go back (missing required file, or not confirmed).
     */
    private boolean collectOptions(MigrationStep step, ApplicationArguments args, Map<String, String> extra) {
        Map<String, Path> found = new LinkedHashMap<>();
        for (StepOption o : step.options()) {
            if (args.containsOption(o.getName()) || extra.containsKey(o.getName())) {
                continue;
            }
            Path file = Stream.of(o.getSampleName() + ".csv", o.getSampleName() + ".xlsx",
                            o.getSampleName() + "-template.csv", o.getSampleName() + "-template.xlsx")
                    .map(SOURCE_OF_TRUTH::resolve)
                    .filter(Files::isRegularFile).findFirst().orElse(null);
            if (file == null) {
                if (o.isRequired()) {
                    System.out.println("Step " + step.order() + " needs " + SOURCE_OF_TRUTH.resolve(o.getSampleName() + ".csv")
                            + " (or -template.csv / .xlsx): " + o.getDescription() + ". Put it there and choose again.");
                    return false;
                }
                System.out.println("Step " + step.order() + ": optional " + SOURCE_OF_TRUTH.resolve(o.getSampleName() + ".csv")
                        + " not found, skipping it. (" + o.getDescription() + ")");
                continue;
            }
            found.put(o.getName(), file);
        }
        if (found.isEmpty()) {
            return true;
        }
        System.out.println("\nStep " + step.order() + " will read:");
        found.forEach((name, file) -> System.out.println("  " + file.toAbsolutePath()));
        String ok = prompter.ask("Use these files? [Y/n]: ");
        if (ok == null || (!ok.isBlank() && !ok.equalsIgnoreCase("y") && !ok.equalsIgnoreCase("yes"))) {
            System.out.println("Not confirmed. Going back.");
            return false;
        }
        found.forEach((name, file) -> extra.put(name, file.toString()));
        return true;
    }

    private static ApplicationArguments withOptions(ApplicationArguments args, Map<String, String> extra) {
        List<String> all = new ArrayList<>(Arrays.asList(args.getSourceArgs()));
        extra.forEach((k, v) -> all.add("--" + k + "=" + v));
        return new DefaultApplicationArguments(all.toArray(new String[0]));
    }

    // ---- running -----------------------------------------------------------------------------------------

    private void execute(Set<Integer> selected, boolean dryRun, ApplicationArguments args) {
        // Before any migration starts: both databases must be reachable and usable, and the logins safe.
        System.out.println("\nChecking database connections before starting...");
        if (!connections.checkAll(!dryRun)) {
            throw new IllegalStateException("Connection check failed, nothing was run. Fix the problems above.");
        }
        if (dryRun) {
            // A dry run writes nothing (source is SELECT-only in code, destination writes go to CSV), so over-privileged
            // logins are only reported. An actual run refuses to start.
            List<String> findings = safety.violations();
            if (!findings.isEmpty()) {
                System.out.println("\nWarning: DB logins are more privileged than a real run allows (not blocking a dry run):");
                findings.forEach(f -> System.out.println("  - " + f));
            }
        } else {
            safety.verify();
        }

        DryRunCsvSink sink = null;
        if (dryRun) {
            Path dir = Path.of(args.containsOption("dry-run-dir") ? args.getOptionValues("dry-run-dir").get(0)
                    : "dry-run-output/" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
            sink = new DryRunCsvSink(dir);
        }
        DryRunCsvSink csvSink = sink;
        destinations.forEach(d -> {
            d.setDryRun(dryRun);
            d.setDryRunSink(csvSink);
        });
        log.info("Running steps {} (dry-run={})", selected, dryRun);

        for (MigrationStep step : steps) {
            if (!selected.contains(step.order())) {
                continue;
            }
            if (!step.implemented()) {
                log.warn("Skipping step {} ({}): not built yet", step.order(), step.title());
                continue;
            }
            log.info("=== Step {}: {} ===", step.order(), step.title());
            try {
                step.run(new StepContext(dryRun, args));
            } catch (RuntimeException e) {
                throw new IllegalStateException("Stopped at step " + step.order() + " (" + step.title()
                        + "); later steps were NOT run. Fix and rerun: steps are idempotent. Cause: " + describe(e), e);
            }
            log.info("=== Step {} done ===", step.order());
        }
        if (sink != null) {
            sink.logSummary();
        }
        System.out.println(dryRun ? "\nDry run finished. Nothing was written to the databases."
                : "\nActual run finished.");
    }

    private Set<Integer> parseSelection(List<String> option) {
        Set<Integer> all = steps.stream().map(MigrationStep::order).collect(Collectors.toSet());
        Set<String> tokens = option.stream()
                .flatMap(v -> Arrays.stream(v.split("[,\\s]+")))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        if (tokens.contains("all")) {
            return all;
        }
        Set<Integer> selected = new HashSet<>();
        for (String t : tokens) {
            int n;
            try {
                n = Integer.parseInt(t);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Bad steps value '" + t + "'. Use 'all' or numbers.\n" + describeSteps());
            }
            if (!all.contains(n)) {
                throw new IllegalArgumentException("Unknown step " + n + ".\n" + describeSteps());
            }
            selected.add(n);
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("No steps selected.\n" + describeSteps());
        }
        return selected;
    }

    private String describeSteps() {
        return steps.stream().map(s -> "  " + s.order() + ". " + s.title()).collect(Collectors.joining("\n"));
    }

    /** The exception's own message plus its root cause, first lines only. */
    private static String describe(Throwable e) {
        // The login-privilege refusal lists each violation on its own line: show all of them.
        if (e.getMessage() != null && e.getMessage().startsWith("Refusing to run")) {
            return e.getMessage();
        }
        String own = first(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root == e || root.getMessage() == null) {
            return own;
        }
        String cause = first(root.getMessage());
        return own.equals(cause) || own.startsWith(cause) || cause.startsWith(own) ? (cause.length() > own.length() ? cause : own)
                : own + " (cause: " + cause + ")";
    }

    /** The message's first 30 lines (validation errors list one problem per line), each cut at 300 characters. */
    private static String first(String s) {
        String[] lines = s.split("\\R");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 30); i++) {
            String line = lines[i];
            out.append(i == 0 ? "" : "\n").append(line.length() > 300 ? line.substring(0, 300) + "..." : line);
        }
        if (lines.length > 30) {
            out.append("\n ... (").append(lines.length - 30).append(" more)");
        }
        return out.toString();
    }
}
