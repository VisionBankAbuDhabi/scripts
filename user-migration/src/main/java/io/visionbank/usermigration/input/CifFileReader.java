package io.visionbank.usermigration.input;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.visionbank.usermigration.input.RowParsing.blankToNull;
import static io.visionbank.usermigration.input.RowParsing.checkHeaders;
import static io.visionbank.usermigration.input.RowParsing.normalise;

/**
 * Reads the Step 4 and 5 input: a .csv / .xlsx with one column, {@code cif}, one CIF per row. CIFs are read as text
 * (in Excel, format the column as Text so leading zeros are kept). Blank, over-long (app_role.cif is 64
 * characters) and duplicate CIFs are rejected; every problem is listed and nothing is written.
 */
public final class CifFileReader {

    private static final int MAX_LENGTH = 64;

    private CifFileReader() {
    }

    public static List<String> read(Path file) {
        return parse(TabularFileReader.read(file));
    }

    static List<String> parse(List<TabularRow> rows) {
        if (rows.isEmpty()) {
            return List.of();   // an empty list is allowed: the steps then use every customer of the legacy table
        }
        List<String> errors = new ArrayList<>();
        checkHeaders(rows, Set.of("cif"), Set.of("cif"), errors);

        List<String> cifs = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (TabularRow row : rows) {
            Map<String, String> v = normalise(row.getValues());
            String where = "row " + row.getRowNumber() + ": ";
            String cif = blankToNull(v.get("cif"));
            if (cif == null) {
                errors.add(where + "cif is required");
            } else if (cif.length() > MAX_LENGTH) {
                errors.add(where + "cif '" + cif + "' is longer than " + MAX_LENGTH + " characters");
            } else if (!seen.add(cif)) {
                errors.add(where + "duplicate cif '" + cif + "'");
            } else {
                cifs.add(cif);
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("CIF file is invalid, nothing was written:\n - "
                    + String.join("\n - ", errors));
        }
        return cifs;
    }
}
