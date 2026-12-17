package io.visionbank.preprod.staffuser.runner;

import io.visionbank.preprod.staffuser.db.DestinationDb;
import io.visionbank.preprod.staffuser.input.CsvReader;
import io.visionbank.preprod.staffuser.output.DryRunCsv;
import io.visionbank.preprod.staffuser.model.ColumnSpec;
import io.visionbank.preprod.staffuser.model.StaffTables;
import io.visionbank.preprod.staffuser.model.TableSpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loads the entitlements staff-plane tables from CSV into the DB as-is, ids included:
 * staff_module, staff_role, staff_role_module_permission, staff_role_directory_group, staff_user_role (in that order).
 * created_at / updated_at are set by the DB; created_by, updated_by, deleted_by are left empty.
 * <p>
 * With no mode option it shows an interactive menu (check connection / dry run / actual run). Without the menu:
 * {@code --check-connection}, {@code --dry-run} or {@code --load}; {@code --csv-dir=<folder>} (default
 * source-of-truth) holds one CSV per table, named after the table.
 * <p>
 * Safe to re-run: a row whose key (id, or role_id + group_ref) already exists is skipped, never overwritten. All CSVs
 * are read and validated first (types, duplicate keys, foreign keys to the CSVs or the DB); nothing is written if
 * that fails. Each table loads in one transaction.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class LoadRunner implements ApplicationRunner {

    private static final String DEFAULT_CSV_DIR = "source-of-truth";

    private final DestinationDb db;
    private final CsvReader csv;
    private final TransactionTemplate tx;
    private final Prompter prompter;
    /** --dry-run-dir=<folder> for the dry-run CSV files; default dry-run-output/<timestamp>. */
    private Path dryRunDir;

    private final List<TableSpec> tables = StaffTables.all();

    public LoadRunner(DestinationDb db, CsvReader csv,
                      @Qualifier("entitlementsTransactionManager") PlatformTransactionManager txManager,
                      Prompter prompter) {
        this.db = db;
        this.csv = csv;
        this.tx = new TransactionTemplate(txManager);
        this.prompter = prompter;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> dir = args.getOptionValues("csv-dir");
        Path csvDir = Path.of(dir == null || dir.isEmpty() ? DEFAULT_CSV_DIR : dir.get(0));
        List<String> outDir = args.getOptionValues("dry-run-dir");
        dryRunDir = outDir == null || outDir.isEmpty() ? null : Path.of(outDir.get(0));
        if (args.containsOption("check-connection")) {
            if (!checkConnection()) {
                throw new IllegalStateException("Connection check failed.");
            }
        } else if (args.containsOption("dry-run")) {
            load(true, csvDir);
        } else if (args.containsOption("load")) {
            load(false, csvDir);
        } else {
            menu(csvDir);
        }
    }

    // ---- menu --------------------------------------------------------------------------------------------

    private void menu(Path csvDir) {
        while (true) {
            System.out.println("""

                    ===== Pre-prod staff-user load (entitlements DB) =====
                     1) Check DB connection
                     2) Dry run (writes nothing, reports what would be inserted)
                     3) Actual run (writes to the entitlements database)
                     0) Exit""");
            String choice = prompter.ask("Choose an option: ");
            if (choice == null) {
                System.out.println("No input, exiting.");
                return;
            }
            try {
                switch (choice.toLowerCase(Locale.ROOT)) {
                    case "1" -> checkConnection();
                    case "2" -> load(true, csvDir);
                    case "3" -> {
                        System.out.println("\nACTUAL RUN: this WRITES to the entitlements database, from:");
                        tables.forEach(t -> System.out.println("  " + t.getTable() + " <- "
                                + csvDir.resolve(t.getCsvFile()).toAbsolutePath()));
                        String yes = prompter.ask("Type 'yes' to continue, anything else cancels: ");
                        if (yes == null || !yes.equalsIgnoreCase("yes")) {
                            System.out.println("Cancelled, nothing was run.");
                        } else {
                            load(false, csvDir);
                        }
                    }
                    case "0", "q", "quit", "exit" -> {
                        return;
                    }
                    default -> System.out.println("Please enter 0, 1, 2 or 3.");
                }
            } catch (RuntimeException e) {
                System.out.println("\nStopped: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
                System.out.println("You can fix the problem and choose again.");
            }
        }
    }

    /** Connects, and checks every table is readable and the login can INSERT into it. Only SELECTs. */
    private boolean checkConnection() {
        System.out.println("\nEntitlements DB");
        try {
            String[] who = db.query("SELECT current_database(), current_user", (rs, i) ->
                    new String[]{rs.getString(1), rs.getString(2)}).get(0);
            System.out.println("  OK   connected: database=" + who[0] + ", login=" + who[1]);
        } catch (RuntimeException e) {
            System.out.println("  FAIL cannot connect: " + rootMessage(e));
            return false;
        }
        boolean ok = true;
        for (TableSpec t : tables) {
            try {
                Long n = db.query("SELECT count(*) FROM " + t.getTable(), (rs, i) -> rs.getLong(1)).get(0);
                Boolean ins = db.query("SELECT has_table_privilege(current_user, '" + t.getTable() + "', 'INSERT')",
                        (rs, i) -> rs.getBoolean(1)).get(0);
                System.out.println("  " + (ins ? "OK  " : "FAIL") + " " + t.getTable() + ": readable, " + n
                        + " rows, INSERT " + (ins ? "granted" : "NOT granted"));
                ok &= ins;
            } catch (RuntimeException e) {
                System.out.println("  FAIL " + t.getTable() + ": " + rootMessage(e));
                ok = false;
            }
        }
        return ok;
    }

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) {
            e = e.getCause();
        }
        return e.getMessage();
    }

    // ---- load --------------------------------------------------------------------------------------------

    private void load(boolean dryRun, Path csvDir) {
        // 1. Read every CSV and validate it, so a bad file stops the run before anything is written.
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        for (TableSpec t : tables) {
            List<Map<String, Object>> rows = csv.read(csvDir.resolve(t.getCsvFile()), t);
            requireUniqueKeys(t, rows);
            data.put(t.getTable(), rows);
            log.info("Read {} rows for {} from {}", rows.size(), t.getTable(), t.getCsvFile());
        }
        Map<String, Set<String>> existing = new LinkedHashMap<>();
        for (TableSpec t : tables) {
            existing.put(t.getTable(), existingKeys(t));
        }
        requireForeignKeys(data, existing);
        DryRunCsv out = null;
        if (dryRun) {
            log.info("DRY RUN: nothing will be written to the database; the rows go to CSV files instead");
            out = new DryRunCsv(dryRunDir != null ? dryRunDir : Path.of("dry-run-output",
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))));
        }

        // 2. Load table by table (parents first).
        for (TableSpec t : tables) {
            List<Map<String, Object>> toInsert = new ArrayList<>();
            int present = 0;
            for (Map<String, Object> row : data.get(t.getTable())) {
                if (existing.get(t.getTable()).contains(key(t, row))) {
                    present++;
                    if (!dryRun) {
                        log.info("  skip (already present) {} {}", t.getTable(), key(t, row));
                    }
                } else {
                    toInsert.add(row);
                    if (!dryRun) {
                        log.info("  insert {} {}", t.getTable(), key(t, row));
                    }
                }
            }
            if (out != null) {
                out.write(t.getTable(), exportColumns(t), exportRows(t, toInsert));
            }
            if (!dryRun) {
                String sql = insertSql(t);
                tx.executeWithoutResult(s -> toInsert.forEach(row -> db.update(sql, params(t, row))));
            }
            log.info("{}: {} {}, {} already present (skipped)", t.getTable(), toInsert.size(),
                    dryRun ? "would be inserted" : "inserted", present);
        }
        if (out != null) {
            log.info("Dry-run CSV files are in {}", out.getDir().toAbsolutePath());
        }
    }

    /** The columns of the dry-run file: the copied ones, then created_at / updated_at when the DB sets them. */
    private static List<String> exportColumns(TableSpec t) {
        List<String> cols = t.getColumns().stream().map(ColumnSpec::getName).collect(Collectors.toCollection(ArrayList::new));
        if (t.isAudited()) {
            cols.add("created_at");
            cols.add("updated_at");
        }
        return cols;
    }

    private static List<List<Object>> exportRows(TableSpec t, List<Map<String, Object>> rows) {
        String now = OffsetDateTime.now().toString();
        return rows.stream().map(row -> {
            List<Object> values = new ArrayList<>(Arrays.asList(params(t, row)));
            if (t.isAudited()) {
                values.add(now);
                values.add(now);
            }
            return values;
        }).toList();
    }

    private static String insertSql(TableSpec t) {
        List<String> cols = t.getColumns().stream().map(ColumnSpec::getName).collect(Collectors.toCollection(ArrayList::new));
        List<String> values = new ArrayList<>(cols.stream().map(c -> "?").toList());
        if (t.isAudited()) {
            cols.add("created_at");
            values.add("now()");
            cols.add("updated_at");
            values.add("now()");
        }
        return "INSERT INTO " + t.getTable() + " (" + String.join(", ", cols) + ") VALUES ("
                + String.join(", ", values) + ") ON CONFLICT DO NOTHING";
    }

    private static Object[] params(TableSpec t, Map<String, Object> row) {
        return t.getColumns().stream().map(c -> row.get(c.getName())).toArray();
    }

    private static String key(TableSpec t, Map<String, Object> row) {
        return t.keyColumns().stream().map(c -> String.valueOf(row.get(c.getName()))).collect(Collectors.joining(" | "));
    }

    private Set<String> existingKeys(TableSpec t) {
        String cols = t.keyColumns().stream().map(ColumnSpec::getName).collect(Collectors.joining(", "));
        int n = t.keyColumns().size();
        Set<String> keys = new HashSet<>();
        db.query("SELECT " + cols + " FROM " + t.getTable(), (rs, i) -> {
            List<String> parts = new ArrayList<>();
            for (int c = 1; c <= n; c++) {
                parts.add(String.valueOf(rs.getObject(c)));
            }
            keys.add(String.join(" | ", parts));
            return null;
        });
        return keys;
    }

    private static void requireUniqueKeys(TableSpec t, List<Map<String, Object>> rows) {
        Set<String> seen = new HashSet<>();
        for (Map<String, Object> row : rows) {
            if (!seen.add(key(t, row))) {
                throw new IllegalArgumentException(t.getCsvFile() + " has a duplicate key: " + key(t, row));
            }
        }
    }

    /** Every foreign key must point at a row in the CSV of the parent table or already in the DB. */
    private void requireForeignKeys(Map<String, List<Map<String, Object>>> data, Map<String, Set<String>> existing) {
        List<String> problems = new ArrayList<>();
        for (TableSpec t : tables) {
            for (ColumnSpec c : t.getColumns()) {
                if (c.getReferences() == null) {
                    continue;
                }
                Set<String> known = new HashSet<>(existing.get(c.getReferences()));
                TableSpec parent = tables.stream().filter(p -> p.getTable().equals(c.getReferences())).findFirst().orElseThrow();
                data.get(parent.getTable()).forEach(r -> known.add(key(parent, r)));
                for (Map<String, Object> row : data.get(t.getTable())) {
                    if (!known.contains(String.valueOf(row.get(c.getName())))) {
                        problems.add(t.getTable() + "." + c.getName() + " = " + row.get(c.getName())
                                + " (row " + key(t, row) + ") has no row in " + c.getReferences());
                    }
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("Foreign keys that point at nothing:\n - "
                    + String.join("\n - ", problems));
        }
    }
}
