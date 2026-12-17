package io.visionbank.usermigration.input;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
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

/** Reads a .csv or .xlsx (first sheet) with a header row into {@link TabularRow}s. Blank rows are skipped. */
public final class TabularFileReader {

    private TabularFileReader() {
    }

    public static List<TabularRow> read(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Input file not found: " + file);
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        try {
            if (name.endsWith(".csv")) {
                return readCsv(file);
            }
            if (name.endsWith(".xlsx")) {
                return readXlsx(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + file, e);
        }
        throw new IllegalArgumentException("Unsupported file type (use .csv or .xlsx): " + file);
    }

    private static List<TabularRow> readCsv(Path file) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();
        List<TabularRow> rows = new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                Map<String, String> values = new LinkedHashMap<>(record.toMap());
                if (!isBlank(values)) {
                    rows.add(new TabularRow((int) record.getRecordNumber() + 1, values));
                }
            }
        }
        return rows;
    }

    private static List<TabularRow> readXlsx(Path file) throws IOException {
        List<TabularRow> rows = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (InputStream in = Files.newInputStream(file); Workbook workbook = WorkbookFactory.create(in)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) {
                return rows;
            }
            int cols = header.getLastCellNum();
            for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (int c = 0; c < cols; c++) {
                    String key = formatter.formatCellValue(header.getCell(c)).trim();
                    if (key.isEmpty()) {
                        continue;
                    }
                    Cell cell = row.getCell(c);
                    values.put(key, cell == null ? "" : formatter.formatCellValue(cell).trim());
                }
                if (!isBlank(values)) {
                    rows.add(new TabularRow(r + 1, values));
                }
            }
        } catch (org.apache.poi.ooxml.POIXMLException e) {
            if (String.valueOf(e.getMessage()).contains("Strict")) {
                throw new IllegalArgumentException(file + " was saved as 'Strict Open XML Spreadsheet', which cannot be "
                        + "read. Save it as a normal 'Excel Workbook (.xlsx)' or as .csv and try again.", e);
            }
            throw e;
        }
        return rows;
    }

    private static boolean isBlank(Map<String, String> values) {
        return values.values().stream().allMatch(v -> v == null || v.isBlank());
    }
}
