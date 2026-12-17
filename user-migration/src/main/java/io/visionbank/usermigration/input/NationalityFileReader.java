package io.visionbank.usermigration.input;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the nationality master (.csv/.xlsx, e.g. {@code source-of-truth/nationality-master.csv}): country name -> {@code countryId}.
 * A name is looked up case-insensitively against {@code displayName} first, then the {@code aliases[n]} columns, then
 * the ISO codes ({@code iso3166Alpha3}, {@code iso3166Alpha2}); the first row to claim a name keeps it, so a display
 * name always wins over somebody else's alias. Rows that are not active or are deleted are ignored.
 */
public final class NationalityFileReader {

    private NationalityFileReader() {
    }

    /** Lookup key: upper case, trimmed, inner whitespace collapsed. */
    public static String key(String name) {
        return name == null ? null : name.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    public static Map<String, String> read(Path file) {
        List<TabularRow> rows = TabularFileReader.read(file);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The nationality file has no data rows");
        }
        Map<String, String> first = rows.get(0).getValues();
        if (!first.containsKey("countryId") || !first.containsKey("displayName")) {
            throw new IllegalArgumentException("The nationality file needs the columns 'countryId' and 'displayName' "
                    + "(found: " + first.keySet() + ")");
        }
        Map<String, String> byDisplayName = new HashMap<>();
        Map<String, String> byAlias = new HashMap<>();
        Map<String, String> byCode = new HashMap<>();
        for (TabularRow row : rows) {
            Map<String, String> v = row.getValues();
            String id = clean(v.get("countryId"));
            if (id == null || "false".equalsIgnoreCase(clean(v.get("active"))) || "true".equalsIgnoreCase(clean(v.get("isDeleted")))) {
                continue;
            }
            put(byDisplayName, v.get("displayName"), id);
            v.forEach((header, value) -> {
                if (header.startsWith("aliases[")) {
                    put(byAlias, value, id);
                }
            });
            put(byCode, v.get("iso3166Alpha3"), id);
            put(byCode, v.get("iso3166Alpha2"), id);
        }
        Map<String, String> out = new HashMap<>(byCode);
        out.putAll(byAlias);
        out.putAll(byDisplayName);   // display names win
        return out;
    }

    private static void put(Map<String, String> map, String name, String id) {
        String k = key(clean(name));
        if (k != null) {
            map.putIfAbsent(k, id);
        }
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
