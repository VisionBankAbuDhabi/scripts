package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewRoleModulePermission;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Writes role permissions into the entitlements DB's {@code role_module_permission}
 * (override with {@code migration.role-permissions.table}). Upsert on id, INSERT/UPDATE only.
 */
@Component
public class NewRoleModulePermissionRepository {

    private final DestinationDb db;
    private final String table;

    public NewRoleModulePermissionRepository(@Qualifier("entitlementsDb") DestinationDb db,
                                             @Value("${migration.role-permissions.table:role_module_permission}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public Set<UUID> findAllIds() {
        return new HashSet<>(db.query("SELECT id FROM " + table, (rs, i) -> rs.getObject(1, UUID.class)));
    }

    public void upsertAll(List<NewRoleModulePermission> permissions) {
        String sql = "INSERT INTO " + table + " (id, role_id, module_id, permission, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET role_id = EXCLUDED.role_id, module_id = EXCLUDED.module_id, "
                + "permission = EXCLUDED.permission, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, permissions.stream().map(p -> BaseColumns.concat(new Object[]{
                p.getId(), p.getRoleId(), p.getModuleId(), p.getPermission()},
                BaseColumns.args(p, now))).toList());
    }
}
