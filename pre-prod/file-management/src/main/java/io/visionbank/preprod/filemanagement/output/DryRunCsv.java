package io.visionbank.preprod.filemanagement.output;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Dry run only: writes the rows that WOULD be inserted into one CSV per table ({@code <table>.csv}) in a folder, in
 * the same shape as the source CSVs (bare NULL for SQL NULL, True/False booleans, text quoted), so they can be reviewed.
 * created_at / updated_at are the time of the dry run (the real insert uses the DB's now()). Nothing touches the DB.
 */
@Slf4j
public final class DryRunCsv {

    private final Path dir;

    public DryRunCsv(Path dir) {
        this.dir = dir;
    }

    public Path getDir() {
        return dir;
    }

    public void write(String table, List<String> columns, List<List<Object>> rows) {
        Path file = dir.resolve(table + ".csv");
        try {
            Files.createDirectories(dir);
            try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                w.write(columns.stream().map(DryRunCsv::quote).collect(Collectors.joining(",")));
                w.write("\n");
                for (List<Object> row : rows) {
                    w.write(row.stream().map(DryRunCsv::cell).collect(Collectors.joining(",")));
                    w.write("\n");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write the dry-run file " + file, e);
        }
        log.info("  dry-run file: {} ({} rows)", file.toAbsolutePath(), rows.size());
    }

    private static String cell(Object v) {
        if (v == null) {
            return "NULL";
        }
        if (v instanceof Boolean b) {
            return b ? "True" : "False";
        }
        if (v instanceof Number) {
            return v.toString();
        }
        return quote(v.toString());
    }

    private static String quote(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
