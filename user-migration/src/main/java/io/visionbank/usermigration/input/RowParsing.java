package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.BaseRow;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Parsing helpers shared by the input-file readers. Header names are normalised (case, underscores,
 * spaces, dashes ignored) so both DB-style (module_slug) and field-style (moduleSlug) headers work.
 */
final class RowParsing {

    /** BaseEntity columns, normalised. Accepted in every entitlements-DB input file. */
    static final Set<String> BASE_COLUMNS = Set.of(
            "isactive", "isdeleted", "createdat", "createdby", "updatedat", "updatedby", "deletedby");

    private RowParsing() {
    }

    static String norm(String header) {
        return header.replace("﻿", "").replaceAll("[_\\s-]", "").toLowerCase(Locale.ROOT);
    }

    static String blankToNull(String s) {
        // "NULL" is how a database export (e.g. Postgres COPY / a SQL client's CSV) writes an empty value.
        return s == null || s.isBlank() || s.trim().equals("NULL") ? null : s.trim();
    }

    static Map<String, String> normalise(Map<String, String> raw) {
        Map<String, String> out = new HashMap<>();
        raw.forEach((k, val) -> out.put(norm(k), val));
        return out;
    }

    /** Reports unknown headers (a typo must never silently drop data) and missing required ones. */
    static void checkHeaders(List<TabularRow> rows, Set<String> known, Set<String> required, List<String> errors) {
        Set<String> present = new HashSet<>();
        for (String header : rows.get(0).getValues().keySet()) {
            present.add(norm(header));
            if (!known.contains(norm(header))) {
                errors.add("Unknown column '" + header + "' (expected the entity's columns)");
            }
        }
        for (String req : required) {
            if (!present.contains(req)) {
                errors.add("Missing required column '" + req + "'");
            }
        }
    }

    static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> out = new HashSet<>(a);
        out.addAll(b);
        return out;
    }

    static Boolean bool(Map<String, String> v, String key, boolean dflt, String where, List<String> errors) {
        String s = blankToNull(v.get(key));
        if (s == null) {
            return dflt;
        }
        switch (s.toLowerCase(Locale.ROOT)) {
            case "true", "t", "yes", "y", "1":
                return true;
            case "false", "f", "no", "n", "0":
                return false;
            default:
                errors.add(where + key + " '" + s + "' is not a boolean (true/false)");
                return dflt;
        }
    }

    /**
     * Accepts ISO-8601 as is, and also the database-export style "2026-10-12 10:32:06.180978+00": a space instead
     * of the T, and an offset of "+00", "+05" or "+0530" instead of "+00:00".
     */
    private static String isoTimestamp(String s) {
        String t = s.replaceFirst("^(\\d{4}-\\d{2}-\\d{2}) (?=\\d)", "$1T");
        if (t.matches(".*[+-]\\d{2}$")) {
            t = t + ":00";
        } else if (t.matches(".*[+-]\\d{4}$")) {
            t = t.substring(0, t.length() - 2) + ":" + t.substring(t.length() - 2);
        }
        return t;
    }

    static Instant instant(Map<String, String> v, String key, String where, List<String> errors) {
        String s = blankToNull(v.get(key));
        if (s == null) {
            return null;
        }
        try {
            String iso = isoTimestamp(s);
            return iso.endsWith("Z") ? Instant.parse(iso) : OffsetDateTime.parse(iso).toInstant();
        } catch (RuntimeException e) {
            errors.add(where + key + " '" + s + "' is not a timestamp with an offset (e.g. 2025-01-31T10:00:00Z or 2025-01-31 10:00:00+00)");
            return null;
        }
    }

    /** UUID cell; null (and an error) if present but malformed, null (no error) if blank. */
    static UUID uuid(Map<String, String> v, String key, String where, List<String> errors) {
        String s = blankToNull(v.get(key));
        if (s == null) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            errors.add(where + key + " '" + s + "' is not a UUID");
            return null;
        }
    }

    static void applyBase(BaseRow.BaseRowBuilder<?, ?> b, Map<String, String> v, String where, List<String> errors) {
        b.isActive(bool(v, "isactive", true, where, errors));
        b.isDeleted(bool(v, "isdeleted", false, where, errors));
        // createdat / updatedat in a file are accepted but ignored: the migration always stamps the current time.
        b.createdBy(blankToNull(v.get("createdby")));
        b.updatedBy(blankToNull(v.get("updatedby")));
        b.deletedBy(blankToNull(v.get("deletedby")));
    }
}
