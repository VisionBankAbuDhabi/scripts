package io.visionbank.usermigration.db;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqlGuardTest {

    @Test
    void sourceAllowsSelectOnly() {
        assertDoesNotThrow(() -> SqlGuard.requireReadOnly("SELECT id, updated_at FROM users WHERE name = 'delete me'"));
        assertDoesNotThrow(() -> SqlGuard.requireReadOnly("WITH x AS (SELECT 1 AS a) SELECT a FROM x"));
        for (String bad : new String[]{
                "UPDATE users SET a = 1", "DELETE FROM users", "INSERT INTO t VALUES (1)",
                "SELECT * INTO copy FROM users", "EXEC sp_who", "DROP TABLE users",
                "SELECT 1; DELETE FROM users", "SELECT 1 -- ok\n; UPDATE t SET a=1",
                "WITH x AS (SELECT 1) DELETE FROM users", "MERGE t USING s ON 1=1 WHEN MATCHED THEN DELETE"}) {
            assertThrows(IllegalStateException.class, () -> SqlGuard.requireReadOnly(bad), bad);
        }
    }

    @Test
    void destinationAllowsDataWritesOnly() {
        assertDoesNotThrow(() -> SqlGuard.requireDataWriteOnly(
                "INSERT INTO users (id, name) VALUES (?, ?) ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name"));
        assertDoesNotThrow(() -> SqlGuard.requireDataWriteOnly("UPDATE users SET name = ? WHERE id = ?"));
        assertDoesNotThrow(() -> SqlGuard.requireDataWriteOnly("SELECT id FROM users WHERE id = ?"));
        for (String bad : new String[]{
                "CREATE TABLE x (id int)", "ALTER TABLE users ADD COLUMN c int", "DROP TABLE users",
                "TRUNCATE users", "DELETE FROM users", "GRANT ALL ON users TO bob",
                "SELECT * INTO newt FROM users", "INSERT INTO t VALUES (1); DROP TABLE t",
                "WITH d AS (DELETE FROM users RETURNING *) SELECT * FROM d", "COPY users FROM PROGRAM 'x'"}) {
            assertThrows(IllegalStateException.class, () -> SqlGuard.requireDataWriteOnly(bad), bad);
        }
    }
}
