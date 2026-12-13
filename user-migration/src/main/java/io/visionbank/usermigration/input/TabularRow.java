package io.visionbank.usermigration.input;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/** One data row of a CSV/XLSX input file. Keys are the header names exactly as written in the file. */
@Getter
@AllArgsConstructor
public class TabularRow {

    /** 1-based row number in the file, counting the header as row 1 (as a spreadsheet shows it). */
    private final int rowNumber;
    private final Map<String, String> values;
}
