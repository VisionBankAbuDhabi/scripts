package io.visionbank.usermigration.db;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Last line of defence in code: every statement sent to either DB passes through here first.
 * The real guarantee is the DB login's privileges (verified at startup by {@code SafetyPreflight});
 * this guard stops a coding mistake before it ever reaches the wire.
 */
final class SqlGuard {

    private static final Pattern STRING_LITERAL = Pattern.compile("'(?:[^']|'')*'");
    private static final Pattern LINE_COMMENT = Pattern.compile("--[^\\r\\n]*");
    private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    /** Source: SELECT only. */
    private static final Set<String> SOURCE_FIRST = Set.of("select", "with");
    private static final Set<String> SOURCE_FORBIDDEN = Set.of(
            "insert", "update", "delete", "merge", "drop", "alter", "create", "truncate",
            "exec", "execute", "grant", "revoke", "into", "openrowset", "openquery", "bulk");

    /** Destination: data writes only (INSERT / UPDATE / SELECT); no DDL, no DELETE/TRUNCATE. */
    private static final Set<String> DEST_FIRST = Set.of("select", "with", "insert", "update");
    private static final Set<String> DEST_FORBIDDEN = Set.of(
            "delete", "truncate", "drop", "alter", "create", "grant", "revoke",
            "copy", "execute", "call", "vacuum", "reindex", "cluster", "refresh");

    private SqlGuard() {
    }

    static void requireReadOnly(String sql) {
        check("SOURCE (read-only)", sql, SOURCE_FIRST, SOURCE_FORBIDDEN, true);
    }

    static void requireDataWriteOnly(String sql) {
        check("DESTINATION (data writes only)", sql, DEST_FIRST, DEST_FORBIDDEN, false);
    }

    private static void check(String target, String sql, Set<String> allowedFirst,
                              Set<String> forbidden, boolean forbidInto) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("Empty SQL for " + target);
        }
        String s = BLOCK_COMMENT.matcher(sql).replaceAll(" ");
        s = LINE_COMMENT.matcher(s).replaceAll(" ");
        s = STRING_LITERAL.matcher(s).replaceAll("''").toLowerCase(Locale.ROOT).trim();

        if (s.contains(";")) {
            throw reject(target, sql, "multiple statements (';') are not allowed");
        }
        String first = s.split("\\s+|\\(", 2)[0];
        if (!allowedFirst.contains(first)) {
            throw reject(target, sql, "statement must start with one of " + allowedFirst);
        }
        for (String word : forbidden) {
            if (word.equals("into") && !forbidInto) {
                continue;
            }
            if (Pattern.compile("\\b" + word + "\\b").matcher(s).find()) {
                throw reject(target, sql, "forbidden keyword '" + word + "'");
            }
        }
        // Postgres: SELECT ... INTO new_table creates a table.
        if (!forbidInto && first.equals("select") && Pattern.compile("\\binto\\b").matcher(s).find()) {
            throw reject(target, sql, "SELECT ... INTO creates a table");
        }
    }

    private static IllegalStateException reject(String target, String sql, String why) {
        return new IllegalStateException("Blocked SQL on " + target + ": " + why + " -> " + sql);
    }
}
