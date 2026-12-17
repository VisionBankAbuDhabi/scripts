package io.visionbank.usermigration.db;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dry-run output: instead of writing to a new DB, every batch the steps would have upserted is appended to a CSV
 * file in one folder, one file per destination table ({@code <db>.<table>.csv}, header = the INSERT column list,
 * one line per row). Files are created fresh on the first write of a run. Nothing here touches a database.
 *
 * <p>The files contain personal data: keep the folder out of git and delete it after review.
 */
@Slf4j
public class DryRunCsvSink {

    private static final Pattern INSERT = Pattern.compile(
            "(?is)^\\s*INSERT\\s+INTO\\s+([\\w.]+)\\s*\\((.*?)\\)\\s*VALUES");

    private final Path dir;
    private final Map<Path, Integer> rowCounts = new LinkedHashMap<>();

    public DryRunCsvSink(Path dir) {
        this.dir = dir;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create dry-run output folder " + dir, e);
        }
    }

    public Path getDir() {
        return dir;
    }

    /** Appends the rows of one INSERT batch to the CSV of its table. */
    public synchronized void record(String dbName, String sql, List<Object[]> rows) {
        Matcher m = INSERT.matcher(sql);
        if (!m.find()) {
            log.warn("[dry-run][{}] not an INSERT, not exported to CSV: {}", dbName, sql);
            return;
        }
        String table = m.group(1);
        List<String> columns = Arrays.stream(m.group(2).split(",")).map(String::trim).toList();
        Path file = dir.resolve(dbName + "." + table + ".csv");
        boolean first = !rowCounts.containsKey(file);
        try (CSVPrinter out = new CSVPrinter(Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, first ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND),
                CSVFormat.DEFAULT)) {
            if (first) {
                out.printRecord(columns);
            }
            for (Object[] row : rows) {
                if (row.length != columns.size()) {
                    throw new IllegalStateException("Row has " + row.length + " values but " + table + " has "
                            + columns.size() + " columns");
                }
                List<String> cells = new ArrayList<>(row.length);
                for (Object v : row) {
                    cells.add(format(v));
                }
                out.printRecord(cells);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
        rowCounts.merge(file, rows.size(), Integer::sum);
    }

    /** Logs where the files are and how many rows each holds. */
    public synchronized void logSummary() {
        if (rowCounts.isEmpty()) {
            log.info("[dry-run] no rows would have been written; no CSV files created in {}", dir);
            return;
        }
        StringBuilder sb = new StringBuilder("[dry-run] CSV files for review in " + dir.toAbsolutePath() + ":");
        rowCounts.forEach((f, n) -> sb.append("\n  ").append(f.getFileName()).append(": ").append(n).append(" rows"));
        sb.append("\nThese files contain personal data: do not commit them, delete them after review.");
        log.info(sb.toString());
    }

    private static String format(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof byte[] bytes) {
            return HexFormat.of().formatHex(bytes);
        }
        return v.toString();
    }
}
