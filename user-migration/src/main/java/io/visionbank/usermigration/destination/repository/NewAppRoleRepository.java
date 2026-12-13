package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewAppRole;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Writes roles into the entitlements DB's {@code app_role} (override with {@code migration.roles.table}).
 * Upsert on id, INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewAppRoleRepository {

    private final DestinationDb db;
    private final String table;

    public NewAppRoleRepository(@Qualifier("entitlementsDb") DestinationDb db,
                                @Value("${migration.roles.table:app_role}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public Set<UUID> findAllIds() {
        return new HashSet<>(db.query("SELECT id FROM " + table, (rs, i) -> rs.getObject(1, UUID.class)));
    }

    /** Ids of template roles (cif is null) of a role type, e.g. the default CSA role. */
    public List<UUID> findTemplateIdsByType(String type) {
        return db.query("SELECT id FROM " + table + " WHERE cif IS NULL AND type = ?",
                (rs, i) -> rs.getObject(1, UUID.class), type);
    }

    /** Ids of template roles (cif is null) by lower-case name. */
    public Map<String, Set<UUID>> findTemplateIdsByName() {
        Map<String, Set<UUID>> out = new HashMap<>();
        db.query("SELECT id, name FROM " + table + " WHERE cif IS NULL", (rs, i) -> {
            out.computeIfAbsent(rs.getString(2).toLowerCase(Locale.ROOT), k -> new HashSet<>())
                    .add(rs.getObject(1, UUID.class));
            return null;
        });
        return out;
    }

    public void upsertAll(List<NewAppRole> roles) {
        String sql = "INSERT INTO " + table + " (id, name, type, cif, template_role_id, status, "
                + BaseColumns.COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, type = EXCLUDED.type, cif = EXCLUDED.cif, "
                + "template_role_id = EXCLUDED.template_role_id, status = EXCLUDED.status, "
                + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, roles.stream().map(r -> BaseColumns.concat(new Object[]{
                r.getId(), r.getName(), r.getType(), r.getCif(), r.getTemplateRoleId(), r.getStatus()},
                BaseColumns.args(r, now))).toList());
    }
}
