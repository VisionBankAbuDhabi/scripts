package io.visionbank.preprod.filemanagement.runner;

import io.visionbank.preprod.filemanagement.db.DestinationDb;
import io.visionbank.preprod.filemanagement.input.FileSchemaCsvReader;
import io.visionbank.preprod.filemanagement.output.DryRunCsv;
import io.visionbank.preprod.filemanagement.input.PdfTemplateCsvReader;
import io.visionbank.preprod.filemanagement.model.FileSchemaRow;
import io.visionbank.preprod.filemanagement.model.PdfTemplateRow;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Loads file_schemas and pdf_templates from CSV into the DB as-is, ids included. created_at / updated_at are set
 * by the DB to now(); registered_by (the "created by") is left empty.
 * <p>
 * With no mode option it shows an interactive menu (check connection / dry run / actual run). Without the menu:
 * {@code --check-connection}, {@code --dry-run} (validate and report, write nothing) or {@code --load} (actual run).
 * Also {@code --schemas-csv=<file>}, {@code --templates-csv=<file>}
 * (defaults: source-of-truth/file_schemas.csv, source-of-truth/pdf_templates.csv).
 * <p>
 * Safe to re-run: a row whose id already exists is skipped (never overwritten). A row whose name already exists
 * under a different id is reported as a conflict and skipped, because name is unique. All rows of one table go in one
 * transaction; any other failure rolls that table back.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class LoadRunner implements ApplicationRunner {

    private static final String DEFAULT_SCHEMAS_CSV = "source-of-truth/file_schemas.csv";
    private static final String DEFAULT_TEMPLATES_CSV = "source-of-truth/pdf_templates.csv";

    private static final String INSERT_SCHEMA = """
            INSERT INTO file_schemas (id, name, description, columns_json, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, now(), now())
            ON CONFLICT DO NOTHING""";
    private static final String INSERT_TEMPLATE = """
            INSERT INTO pdf_templates (id, name, document_type, jurisdiction, version, description,
                                       template_content, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), now())
            ON CONFLICT DO NOTHING""";

    /** --dry-run-dir=<folder> for the dry-run CSV files; default dry-run-output/<timestamp>. */
    private Path dryRunDir;
    /** Per-row "skip"/"insert" lines: only in a real run (a dry run puts the rows in the CSV files instead). */
    private boolean perRowLogs = true;

    private final DestinationDb db;
    private final FileSchemaCsvReader schemaReader;
    private final PdfTemplateCsvReader templateReader;
    private final TransactionTemplate tx;
    private final Prompter prompter;

    public LoadRunner(DestinationDb db, FileSchemaCsvReader schemaReader, PdfTemplateCsvReader templateReader,
                      @Qualifier("fileManagementTransactionManager") PlatformTransactionManager txManager, Prompter prompter) {
        this.prompter = prompter;
        this.db = db;
        this.schemaReader = schemaReader;
        this.templateReader = templateReader;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        Path schemasCsv = Path.of(option(args, "schemas-csv", DEFAULT_SCHEMAS_CSV));
        Path templatesCsv = Path.of(option(args, "templates-csv", DEFAULT_TEMPLATES_CSV));
        String outDir = option(args, "dry-run-dir", null);
        dryRunDir = outDir == null ? null : Path.of(outDir);
        if (args.containsOption("check-connection")) {
            if (!checkConnection()) {
                throw new IllegalStateException("Connection check failed.");
            }
        } else if (args.containsOption("dry-run")) {
            load(true, schemasCsv, templatesCsv);
        } else if (args.containsOption("load")) {
            load(false, schemasCsv, templatesCsv);
        } else {
            menu(schemasCsv, templatesCsv);
        }
    }

    // ---- menu --------------------------------------------------------------------------------------------

    private void menu(Path schemasCsv, Path templatesCsv) {
        while (true) {
            System.out.println("""

                    ===== Pre-prod file-management load =====
                     1) Check DB connection
                     2) Dry run (writes nothing, reports what would be inserted)
                     3) Actual run (writes to the file-management database)
                     0) Exit""");
            String choice = prompter.ask("Choose an option: ");
            if (choice == null) {
                System.out.println("No input, exiting.");
                return;
            }
            try {
                switch (choice.toLowerCase(Locale.ROOT)) {
                    case "1" -> checkConnection();
                    case "2" -> load(true, schemasCsv, templatesCsv);
                    case "3" -> {
                        System.out.println("\nACTUAL RUN: this WRITES to the file-management database.");
                        System.out.println("  file schemas : " + schemasCsv.toAbsolutePath());
                        System.out.println("  pdf templates: " + templatesCsv.toAbsolutePath());
                        String yes = prompter.ask("Type 'yes' to continue, anything else cancels: ");
                        if (yes == null || !yes.equalsIgnoreCase("yes")) {
                            System.out.println("Cancelled, nothing was run.");
                        } else {
                            load(false, schemasCsv, templatesCsv);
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

    /** Connects, and checks both tables are readable and the login can INSERT into them. Only SELECTs. */
    private boolean checkConnection() {
        System.out.println("\nFile-management DB");
        boolean ok = true;
        try {
            String[] who = db.query("SELECT current_database(), current_user", (rs, i) ->
                    new String[]{rs.getString(1), rs.getString(2)}).get(0);
            System.out.println("  OK   connected: database=" + who[0] + ", login=" + who[1]);
        } catch (RuntimeException e) {
            System.out.println("  FAIL cannot connect: " + rootMessage(e));
            return false;
        }
        for (String table : List.of("file_schemas", "pdf_templates")) {
            try {
                Long n = db.query("SELECT count(*) FROM " + table, (rs, i) -> rs.getLong(1)).get(0);
                Boolean ins = db.query("SELECT has_table_privilege(current_user, '" + table + "', 'INSERT')",
                        (rs, i) -> rs.getBoolean(1)).get(0);
                System.out.println("  " + (ins ? "OK  " : "FAIL") + " " + table + ": readable, " + n + " rows, INSERT "
                        + (ins ? "granted" : "NOT granted"));
                ok &= ins;
            } catch (RuntimeException e) {
                System.out.println("  FAIL " + table + ": " + rootMessage(e));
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

    private void load(boolean dryRun, Path schemasCsv, Path templatesCsv) {
        perRowLogs = !dryRun;
        // Read and validate both files first, so a bad file stops the run before anything is written.
        List<FileSchemaRow> schemas = schemaReader.read(schemasCsv);
        List<PdfTemplateRow> templates = templateReader.read(templatesCsv);
        requireUnique("file_schemas", schemas.stream().map(FileSchemaRow::getId).toList(),
                schemas.stream().map(FileSchemaRow::getName).toList());
        requireUnique("pdf_templates", templates.stream().map(PdfTemplateRow::getId).toList(),
                templates.stream().map(PdfTemplateRow::getName).toList());
        log.info("Read {} file schemas from {} and {} PDF templates from {}{}", schemas.size(), schemasCsv,
                templates.size(), templatesCsv, dryRun ? " (DRY RUN: nothing will be written)" : "");

        DryRunCsv out = !dryRun ? null : new DryRunCsv(dryRunDir != null ? dryRunDir : Path.of("dry-run-output",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))));
        boolean ok = loadSchemas(schemas, dryRun, out);
        ok &= loadTemplates(templates, dryRun, out);
        if (out != null) {
            log.info("Dry-run CSV files are in {}", out.getDir().toAbsolutePath());
        }
        if (!ok) {
            throw new IllegalStateException("Finished with conflicts or failures, see the log above.");
        }
    }

    private boolean loadSchemas(List<FileSchemaRow> rows, boolean dryRun, DryRunCsv out) {
        Map<UUID, String> existingById = existing("file_schemas");
        Map<String, UUID> existingByName = existingByName("file_schemas");
        int[] counts = new int[3];   // to insert, already present, conflicts
        List<FileSchemaRow> toInsert = new java.util.ArrayList<>();
        for (FileSchemaRow r : rows) {
            switch (classify(r.getId(), r.getName(), existingById, existingByName)) {
                case NEW -> { toInsert.add(r); counts[0]++; }
                case PRESENT -> counts[1]++;
                case NAME_CONFLICT -> counts[2]++;
            }
        }
        if (out != null) {
            String now = OffsetDateTime.now().toString();
            out.write("file_schemas", List.of("id", "name", "description", "columns_json", "active", "created_at", "updated_at"),
                    toInsert.stream().map(r -> java.util.Arrays.<Object>asList(r.getId(), r.getName(), r.getDescription(),
                            r.getColumnsJson(), r.isActive(), now, now)).toList());
        }
        if (!dryRun) {
            tx.executeWithoutResult(s -> toInsert.forEach(r -> db.update(INSERT_SCHEMA, r.getId(), r.getName(),
                    r.getDescription(), r.getColumnsJson(), r.isActive())));
        }
        return summary("file_schemas", counts, dryRun);
    }

    private boolean loadTemplates(List<PdfTemplateRow> rows, boolean dryRun, DryRunCsv out) {
        Map<UUID, String> existingById = existing("pdf_templates");
        Map<String, UUID> existingByName = existingByName("pdf_templates");
        int[] counts = new int[3];
        List<PdfTemplateRow> toInsert = new java.util.ArrayList<>();
        for (PdfTemplateRow r : rows) {
            switch (classify(r.getId(), r.getName(), existingById, existingByName)) {
                case NEW -> { toInsert.add(r); counts[0]++; }
                case PRESENT -> counts[1]++;
                case NAME_CONFLICT -> counts[2]++;
            }
        }
        if (out != null) {
            String now = OffsetDateTime.now().toString();
            out.write("pdf_templates", List.of("id", "name", "document_type", "jurisdiction", "version", "description",
                            "template_content", "active", "created_at", "updated_at"),
                    toInsert.stream().map(r -> java.util.Arrays.<Object>asList(r.getId(), r.getName(), r.getDocumentType(),
                            r.getJurisdiction(), r.getVersion(), r.getDescription(), r.getTemplateContent(), r.isActive(),
                            now, now)).toList());
        }
        if (!dryRun) {
            tx.executeWithoutResult(s -> toInsert.forEach(r -> db.update(INSERT_TEMPLATE, r.getId(), r.getName(),
                    r.getDocumentType(), r.getJurisdiction(), r.getVersion(), r.getDescription(),
                    r.getTemplateContent(), r.isActive())));
        }
        return summary("pdf_templates", counts, dryRun);
    }

    private enum Outcome { NEW, PRESENT, NAME_CONFLICT }

    private Outcome classify(UUID id, String name, Map<UUID, String> byId, Map<String, UUID> byName) {
        if (byId.containsKey(id)) {
            if (perRowLogs) {
                log.info("  skip (id already present): {} {}", id, name);
            }
            return Outcome.PRESENT;
        }
        UUID other = byName.get(name);
        if (other != null) {
            log.warn("  CONFLICT: name '{}' already exists in the DB with id {} (CSV id {}); not inserted",
                    name, other, id);
            return Outcome.NAME_CONFLICT;
        }
        if (perRowLogs) {
            log.info("  {}: {} {}", "insert", id, name);
        }
        return Outcome.NEW;
    }

    private boolean summary(String table, int[] c, boolean dryRun) {
        log.info("{}: {} {}, {} already present (skipped), {} name conflicts (skipped)", table,
                c[0], dryRun ? "would be inserted" : "inserted", c[1], c[2]);
        return c[2] == 0;
    }

    private Map<UUID, String> existing(String table) {
        Map<UUID, String> m = new HashMap<>();
        db.query("SELECT id, name FROM " + table, (rs, i) -> {
            m.put(rs.getObject(1, UUID.class), rs.getString(2));
            return null;
        });
        return m;
    }

    private Map<String, UUID> existingByName(String table) {
        Map<String, UUID> m = new HashMap<>();
        db.query("SELECT id, name FROM " + table, (rs, i) -> {
            m.put(rs.getString(2), rs.getObject(1, UUID.class));
            return null;
        });
        return m;
    }

    private static void requireUnique(String table, List<UUID> ids, List<String> names) {
        Set<UUID> seenIds = new HashSet<>();
        Set<String> seenNames = new HashSet<>();
        for (UUID id : ids) {
            if (!seenIds.add(id)) {
                throw new IllegalArgumentException(table + " CSV has a duplicate id: " + id);
            }
        }
        for (String n : names) {
            if (!seenNames.add(n)) {
                throw new IllegalArgumentException(table + " CSV has a duplicate name: " + n);
            }
        }
    }

    private static String option(ApplicationArguments args, String name, String defaultValue) {
        List<String> v = args.getOptionValues(name);
        return v == null || v.isEmpty() ? defaultValue : v.get(0);
    }
}
