package io.visionbank.preprod.staffuser.input;

import io.visionbank.preprod.staffuser.model.ColumnSpec;
import io.visionbank.preprod.staffuser.model.TableSpec;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Reads a DB-export CSV (header row, bare NULL for SQL NULL, True/False booleans) into rows of the columns of a
 * {@link TableSpec}. Columns the spec does not list (created_at, updated_at, created_by, ...) are ignored.
 */
@Component
public class CsvReader {

    public List<Map<String, Object>> read(Path file, TableSpec spec) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("CSV file not found: " + file.toAbsolutePath());
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                     .setIgnoreEmptyLines(true).build().parse(in)) {
            Map<String, Integer> header = parser.getHeaderMap();
            for (ColumnSpec c : spec.getColumns()) {
                if (c.isRequired() && c.getDefaultValue() == null && !header.containsKey(c.getName())) {
                    throw new IllegalArgumentException(file.getFileName() + ": missing column '" + c.getName()
                            + "' (found " + header.keySet() + ")");
                }
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            for (CSVRecord r : parser) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (ColumnSpec c : spec.getColumns()) {
                    row.put(c.getName(), value(file, r, c, header.containsKey(c.getName())));
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    private static Object value(Path file, CSVRecord r, ColumnSpec c, boolean present) {
        String v = present ? r.get(c.getName()) : null;
        if (v == null || v.isEmpty() || v.equals("NULL")) {
            if (c.getDefaultValue() != null) {
                return c.getDefaultValue();
            }
            if (c.isRequired()) {
                throw new IllegalArgumentException(where(file, r) + ": '" + c.getName() + "' is empty");
            }
            return null;
        }
        try {
            return switch (c.getType()) {
                case UUID -> UUID.fromString(v.trim());
                case TEXT -> v;
                case SMALLINT -> Short.valueOf(v.trim());
                case BOOLEAN -> switch (v.trim().toLowerCase(Locale.ROOT)) {
                    case "true", "t", "1" -> Boolean.TRUE;
                    case "false", "f", "0" -> Boolean.FALSE;
                    default -> throw new IllegalArgumentException("not a boolean");
                };
            };
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(where(file, r) + ": '" + c.getName() + "' is not a valid "
                    + c.getType() + ": " + v);
        }
    }

    private static String where(Path file, CSVRecord r) {
        return file.getFileName() + " record " + r.getRecordNumber();
    }
}
