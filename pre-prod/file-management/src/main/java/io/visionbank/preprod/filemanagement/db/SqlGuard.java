package io.visionbank.preprod.filemanagement.db;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Every statement sent to the DB passes through here first: data writes only (SELECT / INSERT / UPDATE). */
final class SqlGuard {

    private static final Pattern STRING_LITERAL = Pattern.compile("'(?:[^']|'')*'");
    private static final Pattern LINE_COMMENT = Pattern.compile("--[^\\r\\n]*");
    private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    private static final Set<String> ALLOWED_FIRST = Set.of("select", "with", "insert", "update");
    private static final Set<String> FORBIDDEN = Set.of(
            "delete", "truncate", "drop", "alter", "create", "grant", "revoke",
            "copy", "execute", "call", "vacuum", "reindex", "cluster", "refresh");

    private SqlGuard() {
    }

    static void requireDataWriteOnly(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("Empty SQL");
        }
        String s = BLOCK_COMMENT.matcher(sql).replaceAll(" ");
        s = LINE_COMMENT.matcher(s).replaceAll(" ");
        s = STRING_LITERAL.matcher(s).replaceAll("''").toLowerCase(Locale.ROOT).trim();

        if (s.contains(";")) {
            throw reject(sql, "multiple statements (';') are not allowed");
        }
        String first = s.split("\\s+|\\(", 2)[0];
        if (!ALLOWED_FIRST.contains(first)) {
            throw reject(sql, "statement must start with one of " + ALLOWED_FIRST);
        }
        for (String word : FORBIDDEN) {
            if (Pattern.compile("\\b" + word + "\\b").matcher(s).find()) {
                throw reject(sql, "forbidden keyword '" + word + "'");
            }
        }
        if (first.equals("select") && Pattern.compile("\\binto\\b").matcher(s).find()) {
            throw reject(sql, "SELECT ... INTO creates a table");
        }
    }

    private static IllegalStateException reject(String sql, String why) {
        return new IllegalStateException("Blocked SQL (data writes only): " + why + " -> " + sql);
    }
}
