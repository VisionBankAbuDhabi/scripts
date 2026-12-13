package io.visionbank.usermigration.runner;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.db.DryRunCsvSink;
import io.visionbank.usermigration.steps.MigrationStep;
import io.visionbank.usermigration.steps.StepContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Runs the selected steps in chronological order and stops at the first failure (later steps depend on
 * earlier ones). Usage: {@code --steps=all} or {@code --steps=1,3,5}, optionally {@code --dry-run} (writes nothing to the DBs; exports every row that would be
 * written to CSV files, one per table, in {@code --dry-run-dir=<folder>}, default {@code dry-run-output/<timestamp>}).
 * With no {@code --steps}, nothing runs and the step list is printed.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class MigrationRunner implements ApplicationRunner {

    private final List<MigrationStep> steps;
    private final List<DestinationDb> destinations;

    /** {@code destinations} receives every DestinationDb bean (entitlements and identity). */
    public MigrationRunner(List<MigrationStep> steps, List<DestinationDb> destinations) {
        this.steps = steps.stream().sorted(Comparator.comparingInt(MigrationStep::order)).toList();
        this.destinations = destinations;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> option = args.getOptionValues("steps");
        if (option == null || option.isEmpty()) {
            log.info("No --steps given, nothing was run. Use --steps=all or --steps=<numbers>, optionally --dry-run.\n{}",
                    describeSteps());
            return;
        }

        Set<Integer> selected = parseSelection(option);
        boolean dryRun = args.containsOption("dry-run");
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
            log.info("=== Step {}: {} ===", step.order(), step.title());
            try {
                step.run(new StepContext(dryRun, args));
            } catch (RuntimeException e) {
                throw new IllegalStateException("Stopped at step " + step.order() + " (" + step.title()
                        + "); later steps were NOT run. Fix and rerun: steps are idempotent.", e);
            }
            log.info("=== Step {} done ===", step.order());
        }
        if (sink != null) {
            sink.logSummary();
        }
    }

    private Set<Integer> parseSelection(List<String> option) {
        Set<Integer> all = steps.stream().map(MigrationStep::order).collect(Collectors.toSet());
        Set<String> tokens = option.stream()
                .flatMap(v -> Arrays.stream(v.split(",")))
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
                throw new IllegalArgumentException("Bad --steps value '" + t + "'. Use 'all' or numbers.\n" + describeSteps());
            }
            if (!all.contains(n)) {
                throw new IllegalArgumentException("Unknown step " + n + ".\n" + describeSteps());
            }
            selected.add(n);
        }
        return selected;
    }

    private String describeSteps() {
        return steps.stream().map(s -> "  " + s.order() + ". " + s.title()).collect(Collectors.joining("\n"));
    }
}
