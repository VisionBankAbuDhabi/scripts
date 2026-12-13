package io.visionbank.usermigration.input;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static io.visionbank.usermigration.input.RowParsing.blankToNull;
import static io.visionbank.usermigration.input.RowParsing.normalise;

/**
 * Reads the legacy-to-new module mapping: a .csv / .xlsx with the new module's {@code id} and the column
 * "Legacy DB module slug" (other columns are ignored, so the module sheet itself can be used). Rows with an empty
 * legacy slug are skipped (the module has no legacy counterpart). Returns legacy slug (lower-case) -> new module id.
 */
public final class ModuleMapFileReader {

    private static final String ID = "id";
    private static final String LEGACY_SLUG = "legacydbmoduleslug";

    private ModuleMapFileReader() {
    }

    public static Map<String, UUID> read(Path file) {
        List<TabularRow> rows = TabularFileReader.read(file);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The module map file has no data rows");
        }
        List<String> errors = new ArrayList<>();
        Map<String, String> first = normalise(rows.get(0).getValues());
        if (!first.containsKey(ID)) {
            errors.add("Missing column 'id'");
        }
        if (!first.containsKey(LEGACY_SLUG)) {
            errors.add("Missing column 'Legacy DB module slug'");
        }
        Map<String, UUID> map = new HashMap<>();
        if (errors.isEmpty()) {
            for (TabularRow row : rows) {
                Map<String, String> v = normalise(row.getValues());
                String slug = blankToNull(v.get(LEGACY_SLUG));
                if (slug == null) {
                    continue;
                }
                String where = "row " + row.getRowNumber() + ": ";
                String id = blankToNull(v.get(ID));
                UUID uuid;
                try {
                    uuid = id == null ? null : UUID.fromString(id);
                } catch (IllegalArgumentException e) {
                    uuid = null;
                }
                if (uuid == null) {
                    errors.add(where + "id '" + id + "' is not a valid UUID");
                } else if (map.put(slug.toLowerCase(Locale.ROOT), uuid) != null) {
                    errors.add(where + "legacy slug '" + slug + "' appears more than once");
                }
            }
        }
        if (map.isEmpty() && errors.isEmpty()) {
            errors.add("No row has a 'Legacy DB module slug'");
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Module map file is invalid:\n - " + String.join("\n - ", errors));
        }
        return map;
    }
}
