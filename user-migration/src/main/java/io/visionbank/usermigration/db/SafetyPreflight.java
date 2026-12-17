package io.visionbank.usermigration.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Called before every migration run (dry or actual) and aborts if either DB login is more powerful than the migration needs:
 * <ul>
 *   <li>source login must not be able to INSERT/UPDATE/DELETE/ALTER/CREATE anything;</li>
 *   <li>destination login must not be able to create objects, own tables or be superuser.</li>
 * </ul>
 * This makes the "read-only source / no schema change on destination" rules hold even if code is wrong.
 */
@Component
public class SafetyPreflight {

    private static final Logger log = LoggerFactory.getLogger(SafetyPreflight.class);

    private final SourceDb source;
    private final List<DestinationDb> destinations;

    /** {@code destinations} receives every DestinationDb bean (entitlements and identity). */
    public SafetyPreflight(SourceDb source, List<DestinationDb> destinations) {
        this.source = source;
        this.destinations = destinations;
    }

    /** Throws if a login is over-privileged. Called by the runner before an ACTUAL run. */
    public void verify() {
        List<String> violations = violations();
        if (!violations.isEmpty()) {
            throw new IllegalStateException("Refusing to run, DB logins are over-privileged:\n - "
                    + String.join("\n - ", violations));
        }
        log.info("Safety preflight passed: source login is read-only, destination login cannot change schema.");
    }

    /** The over-privilege findings (empty if the logins are as restricted as they should be). */
    public List<String> violations() {
        List<String> violations = new ArrayList<>();
        checkSource(violations);
        destinations.forEach(d -> checkDestination(d, violations));
        return violations;
    }

    private void checkSource(List<String> violations) {
        String[] cols = {"db_owner", "db_datawriter", "db_ddladmin", "sysadmin",
                "can_insert", "can_update", "can_delete", "can_alter", "can_create_table"};
        String sql = """
                SELECT
                  ISNULL(IS_MEMBER('db_owner'), 0)       AS db_owner,
                  ISNULL(IS_MEMBER('db_datawriter'), 0)  AS db_datawriter,
                  ISNULL(IS_MEMBER('db_ddladmin'), 0)    AS db_ddladmin,
                  ISNULL(IS_SRVROLEMEMBER('sysadmin'), 0) AS sysadmin,
                  ISNULL(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'INSERT'), 0)       AS can_insert,
                  ISNULL(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'UPDATE'), 0)       AS can_update,
                  ISNULL(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'DELETE'), 0)       AS can_delete,
                  ISNULL(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'ALTER'), 0)        AS can_alter,
                  ISNULL(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'CREATE TABLE'), 0) AS can_create_table
                """;
        source.query(sql, (rs, i) -> {
            for (String c : cols) {
                if (rs.getInt(c) == 1) {
                    violations.add("SOURCE (MSSQL) login has '" + c + "'; grant only db_datareader/SELECT");
                }
            }
            return null;
        });
    }

    private void checkDestination(DestinationDb destination, List<String> violations) {
        String who = "DESTINATION " + destination.getName() + " (Postgres) login";
        destination.query("SELECT rolsuper FROM pg_roles WHERE rolname = current_user", (rs, i) -> {
            if (rs.getBoolean(1)) {
                violations.add(who + " is a superuser");
            }
            return null;
        });
        destination.query("SELECT has_database_privilege(current_user, current_database(), 'CREATE')", (rs, i) -> {
            if (rs.getBoolean(1)) {
                violations.add(who + " has CREATE on the database");
            }
            return null;
        });
        destination.query("""
                SELECT nspname FROM pg_namespace
                WHERE has_schema_privilege(current_user, nspname, 'CREATE')
                  AND nspname NOT LIKE 'pg\\_%' AND nspname <> 'information_schema'
                """, (rs, i) -> {
            violations.add(who + " has CREATE on schema '" + rs.getString(1)
                    + "' (REVOKE CREATE ON SCHEMA " + rs.getString(1) + " FROM PUBLIC / the login)");
            return null;
        });
        destination.query("""
                SELECT schemaname || '.' || tablename FROM pg_tables
                WHERE tableowner = current_user AND schemaname NOT IN ('pg_catalog', 'information_schema')
                """, (rs, i) -> {
            violations.add(who + " OWNS table " + rs.getString(1)
                    + " (owners can ALTER/DROP; use a separate owner role and GRANT INSERT, UPDATE, SELECT)");
            return null;
        });
    }
}
