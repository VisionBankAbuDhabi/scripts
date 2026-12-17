package io.visionbank.preprod.filemanagement.input;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Reads a DB-export CSV (header row, quoted multi-line values, bare NULL for SQL NULL, True/False booleans).
 * Values are taken exactly as in the file (no trimming), except that NULL becomes null.
 */
final class CsvReader {

    private CsvReader() {
    }

    static List<CSVRecord> read(Path file, String... requiredColumns) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("CSV file not found: " + file.toAbsolutePath());
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                     .setIgnoreEmptyLines(true).build().parse(in)) {
            for (String c : requiredColumns) {
                if (!parser.getHeaderMap().containsKey(c)) {
                    throw new IllegalArgumentException(file.getFileName() + ": missing column '" + c
                            + "' (found " + parser.getHeaderMap().keySet() + ")");
                }
            }
            return new ArrayList<>(parser.getRecords());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    /** Value of a column, or null when the CSV holds NULL or an empty cell. */
    static String text(CSVRecord r, String column) {
        String v = r.get(column);
        return v == null || v.isEmpty() || v.equals("NULL") ? null : v;
    }

    static String required(CSVRecord r, String column) {
        String v = text(r, column);
        if (v == null) {
            throw new IllegalArgumentException(where(r) + ": '" + column + "' is empty");
        }
        return v;
    }

    static UUID uuid(CSVRecord r, String column) {
        String v = required(r, column);
        try {
            return UUID.fromString(v.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(where(r) + ": '" + column + "' is not a UUID: " + v);
        }
    }

    static boolean bool(CSVRecord r, String column, boolean defaultValue) {
        String v = text(r, column);
        if (v == null) {
            return defaultValue;
        }
        switch (v.trim().toLowerCase(Locale.ROOT)) {
            case "true", "t", "1" -> {
                return true;
            }
            case "false", "f", "0" -> {
                return false;
            }
            default -> throw new IllegalArgumentException(where(r) + ": '" + column + "' is not a boolean: " + v);
        }
    }

    static Integer integer(CSVRecord r, String column) {
        String v = text(r, column);
        if (v == null) {
            return null;
        }
        try {
            return Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(where(r) + ": '" + column + "' is not an integer: " + v);
        }
    }

    private static String where(CSVRecord r) {
        return "CSV record " + r.getRecordNumber();
    }
}
