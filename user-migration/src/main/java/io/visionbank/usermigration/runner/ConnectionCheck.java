package io.visionbank.usermigration.runner;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.db.SourceDb;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Checks that the databases are reachable and usable, and prints a readable report (never credentials).
 * <ul>
 *   <li>source: connects, then reads one row of every legacy table the migration uses;</li>
 *   <li>destinations: connects, then checks every table the migration writes to (readable and, for a real run,
 *       INSERT and UPDATE privilege) and the user-id sequence.</li>
 * </ul>
 * Runs from the menu, and automatically before any migration starts. Only SELECTs are issued.
 */
@Component
public class ConnectionCheck {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    /** The legacy tables the steps read. */
    private static final List<String> SOURCE_TABLES = List.of(
            "CUS_CUSTOMER", "ENT_USER", "ENT_USER_CUSTOMER", "ENT_USER_ACCESS_PROFILE", "ENT_USER_LIMIT",
            "ENT_USER_LIMIT_DETAIL", "ENT_CORPORATE_LIMIT", "ENT_GLOBAL_LIMIT", "ENT_MODULE_PERMISSION", "ENT_MODULE",
            "ENT_AUTHORITY_MATRIX_SCENARIO", "ENT_AUTHORITY_MATRIX_SCENARIO_CUSTOMER",
            "ENT_AUTHORITY_MATRIX_SCENARIO_GROUP", "ENT_AUTHORITY_MATRIX_SCENARIO_USER");

    private final SourceDb source;
    private final List<DestinationDb> destinations;
    private final Environment env;

    public ConnectionCheck(SourceDb source, List<DestinationDb> destinations, Environment env) {
        this.source = source;
        this.destinations = destinations.stream().sorted(Comparator.comparing(DestinationDb::getName)).toList();
        this.env = env;
    }

    /** Source, then destinations; both are always checked. */
    public boolean checkAll(boolean needWritePrivileges) {
        boolean sourceOk = checkSource();
        boolean destinationsOk = checkDestinations(needWritePrivileges);
        return sourceOk && destinationsOk;
    }

    public boolean checkSource() {
        System.out.println("\nSource (legacy MSSQL, read-only)");
        boolean ok = ping(() -> source.query(
                "SELECT DB_NAME() AS db, SUSER_SNAME() AS login, @@VERSION AS v",
                (rs, i) -> new String[]{rs.getString("db"), rs.getString("login"), firstLine(rs.getString("v"))}).get(0));
        if (!ok) {
            return false;
        }
        for (String table : SOURCE_TABLES) {
            ok &= probe("can read " + table, () -> source.query("SELECT TOP 1 1 FROM " + table, (rs, i) -> 1));
        }
        System.out.println(ok ? "  => source OK" : "  => source has problems");
        return ok;
    }

    /** @param needWritePrivileges true for a real run (INSERT/UPDATE on the tables, USAGE on the sequence) */
    public boolean checkDestinations(boolean needWritePrivileges) {
        boolean all = true;
        for (DestinationDb db : destinations) {
            all &= checkDestination(db, needWritePrivileges);
        }
        return all;
    }

    private boolean checkDestination(DestinationDb db, boolean needWrite) {
        System.out.println("\nDestination " + db.getName() + " (Postgres, data writes only)");
        boolean ok = ping(() -> db.query("SELECT current_database() AS db, current_user AS login, version() AS v",
                (rs, i) -> new String[]{rs.getString("db"), rs.getString("login"), firstLine(rs.getString("v"))}).get(0));
        if (!ok) {
            return false;
        }
        for (Map.Entry<String, String> t : tables(db.getName()).entrySet()) {
            String table = t.getValue();
            if (!IDENTIFIER.matcher(table).matches()) {
                System.out.println("  FAIL  " + t.getKey() + ": invalid table name '" + table + "'");
                ok = false;
                continue;
            }
            boolean readable = probe("can read " + table, () -> db.query("SELECT 1 FROM " + table + " WHERE 1 = 0",
                    (rs, i) -> 1));
            ok &= readable;
            if (readable) {
                ok &= writePrivileges(db, table, needWrite);
            }
        }
        if (db.getName().equals("identity")) {
            ok &= checkSequence(db, needWrite);
        }
        System.out.println(ok ? "  => " + db.getName() + " OK" : "  => " + db.getName() + " has problems");
        return ok;
    }

    private boolean writePrivileges(DestinationDb db, String table, boolean needWrite) {
        try {
            boolean[] p = db.query("SELECT has_table_privilege(current_user, CAST(? AS text), 'INSERT') AS i, "
                            + "has_table_privilege(current_user, CAST(? AS text), 'UPDATE') AS u",
                    (rs, i) -> new boolean[]{rs.getBoolean("i"), rs.getBoolean("u")}, table, table).get(0);
            boolean granted = p[0] && p[1];
            if (granted) {
                System.out.println("  ok    INSERT/UPDATE on " + table);
                return true;
            }
            String missing = (p[0] ? "" : "INSERT ") + (p[1] ? "" : "UPDATE");
            System.out.println((needWrite ? "  FAIL  " : "  warn  ") + "missing " + missing.trim() + " on " + table
                    + (needWrite ? "" : " (not needed for a dry run)"));
            return !needWrite;
        } catch (RuntimeException e) {
            System.out.println("  FAIL  privilege check on " + table + ": " + message(e));
            return false;
        }
    }

    private boolean checkSequence(DestinationDb db, boolean needWrite) {
        String sequence = env.getProperty("migration.user-id.sequence", "user_id_seq");
        if (!IDENTIFIER.matcher(sequence).matches()) {
            System.out.println("  FAIL  invalid sequence name '" + sequence + "'");
            return false;
        }
        boolean ok = probe("can read sequence " + sequence + " (used to preview user ids)",
                () -> db.query("SELECT last_value FROM " + sequence, (rs, i) -> rs.getLong(1)));
        try {
            boolean usage = db.query("SELECT has_sequence_privilege(current_user, CAST(? AS text), 'USAGE')",
                    (rs, i) -> rs.getBoolean(1), sequence).get(0);
            if (usage) {
                System.out.println("  ok    USAGE on sequence " + sequence);
            } else {
                System.out.println((needWrite ? "  FAIL  " : "  warn  ") + "missing USAGE on sequence " + sequence
                        + (needWrite ? " (needed to create users)" : " (not needed for a dry run)"));
                ok &= !needWrite;
            }
        } catch (RuntimeException e) {
            System.out.println("  FAIL  sequence privilege check: " + message(e));
            ok = false;
        }
        return ok;
    }

    /** The tables a destination is written to, names overridable with the same properties the repositories use. */
    private Map<String, String> tables(String dbName) {
        Map<String, String> t = new LinkedHashMap<>();
        if (dbName.equals("entitlements")) {
            t.put("module", env.getProperty("migration.modules.table", "module"));
            t.put("app_role", env.getProperty("migration.roles.table", "app_role"));
            t.put("role_module_permission", env.getProperty("migration.role-permissions.table", "role_module_permission"));
            t.put("user_app_role", env.getProperty("migration.user-app-role.table", "user_app_role"));
            t.put("permission_unit", env.getProperty("migration.permission-unit.table", "permission_unit"));
            t.put("app_limits", env.getProperty("migration.app-limits.table", "app_limits"));
            t.put("authority_matrix", env.getProperty("migration.authority-matrix.table", "authority_matrix"));
            t.put("authority_matrix_scenario", env.getProperty("migration.authority-matrix-scenario.table", "authority_matrix_scenario"));
            t.put("authority_matrix_scenario_group", env.getProperty("migration.authority-matrix-scenario-group.table", "authority_matrix_scenario_group"));
        } else {
            t.put("customer_identity", env.getProperty("migration.customer-identity.table", "customer_identity"));
            t.put("membership", env.getProperty("migration.membership.table", "membership"));
        }
        return t;
    }

    private boolean ping(Supplier<String[]> query) {
        long start = System.nanoTime();
        try {
            String[] r = query.get();
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.println("  connected in " + ms + " ms: database=" + r[0] + ", login=" + r[1]);
            System.out.println("  server: " + r[2]);
            return true;
        } catch (RuntimeException e) {
            System.out.println("  FAIL  could not connect: " + message(e));
            return false;
        }
    }

    private boolean probe(String what, Supplier<?> action) {
        try {
            action.get();
            System.out.println("  ok    " + what);
            return true;
        } catch (RuntimeException e) {
            System.out.println("  FAIL  " + what + ": " + message(e));
            return false;
        }
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        String line = s.strip().split("\\R", 2)[0];
        return line.length() > 120 ? line.substring(0, 120) + "..." : line;
    }

    /** Root cause, first line, credentials redacted: safe to print. */
    private static String message(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String m = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        m = m.split("\\R", 2)[0].replaceAll("(?i)(password|pwd)=[^;&\\s]*", "$1=***");
        return m.length() > 220 ? m.substring(0, 220) + "..." : m;
    }
}
