package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewModule;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes modules into the new ENTITLEMENTS DB with an upsert on the primary key (rerunnable). INSERT/UPDATE only:
 * goes through {@link DestinationDb}, so it can never change schema or delete.
 * The table name comes from {@code migration.modules.table} (default "module"; may be schema-qualified).
 */
@Component
public class NewModuleRepository {

    private final DestinationDb db;
    private final String table;

    public NewModuleRepository(@Qualifier("entitlementsDb") DestinationDb db,
                               @Value("${migration.modules.table:module}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    // In a dry run, modules a step "wrote" are only remembered in memory (see DestinationDb.rememberDryRunRow); every
    // finder below overlays them on what is in the DB, so later steps in the same dry run see them.

    private Map<UUID, NewModule> pending() {
        return db.dryRunRows(table);
    }

    private static boolean live(NewModule m) {
        return !Boolean.FALSE.equals(m.getIsActive()) && !Boolean.TRUE.equals(m.getIsDeleted());
    }

    public Set<UUID> findAllIds() {
        Set<UUID> ids = new HashSet<>(db.query("SELECT id FROM " + table, (rs, i) -> rs.getObject(1, UUID.class)));
        ids.addAll(pending().keySet());
        return ids;
    }

    /** Ids of live and active modules: is_active = true and is_deleted = false. */
    public List<UUID> findLiveActiveIds() {
        return findLiveActiveWithAccessType().stream().map(NewModule::getId).toList();
    }

    /** Live and active modules, with only id and accessType filled in (account-based = "account"). */
    public List<NewModule> findLiveActiveWithAccessType() {
        Map<UUID, NewModule> out = new LinkedHashMap<>();
        db.query("SELECT id, access_type FROM " + table + " WHERE is_active = true AND is_deleted = false ORDER BY name",
                (rs, i) -> NewModule.builder().id(rs.getObject(1, UUID.class)).accessType(rs.getString(2)).build())
                .forEach(m -> out.put(m.getId(), m));
        pending().forEach((id, m) -> {
            if (live(m)) {
                out.put(id, NewModule.builder().id(id).accessType(m.getAccessType()).build());
            } else {
                out.remove(id);
            }
        });
        return new ArrayList<>(out.values());
    }

    /** Ids of live and active modules that have the authority matrix switched on (is_authority_matrix_enabled). */
    public Set<UUID> findAuthorityMatrixEnabledIds() {
        Set<UUID> out = new HashSet<>(db.query("SELECT id FROM " + table
                + " WHERE is_active = true AND is_deleted = false AND is_authority_matrix_enabled = true",
                (rs, i) -> rs.getObject(1, UUID.class)));
        pending().forEach((id, m) -> {
            if (live(m) && Boolean.TRUE.equals(m.getIsAuthorityMatrixEnabled())) {
                out.add(id);
            } else {
                out.remove(id);
            }
        });
        return out;
    }

    /** Module ids by lower-case module_slug (modules without a slug are skipped). */
    public Map<String, UUID> findIdsBySlug() {
        Map<String, UUID> out = new HashMap<>();
        db.query("SELECT id, module_slug FROM " + table + " WHERE module_slug IS NOT NULL", (rs, i) -> {
            out.put(rs.getString(2).toLowerCase(Locale.ROOT), rs.getObject(1, UUID.class));
            return null;
        });
        pending().forEach((id, m) -> {
            if (m.getModuleSlug() != null) {
                out.put(m.getModuleSlug().toLowerCase(Locale.ROOT), id);
            }
        });
        return out;
    }

    public void upsertAll(List<NewModule> modules) {
        modules.forEach(m -> db.rememberDryRunRow(table, m.getId(), m));
        String sql = "INSERT INTO " + table + " (id, name, module_slug, module_type, is_authority_matrix_enabled, "
                + "is_limit_enabled, access_type, account_types, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, module_slug = EXCLUDED.module_slug, "
                + "module_type = EXCLUDED.module_type, "
                + "is_authority_matrix_enabled = EXCLUDED.is_authority_matrix_enabled, "
                + "is_limit_enabled = EXCLUDED.is_limit_enabled, access_type = EXCLUDED.access_type, "
                + "account_types = EXCLUDED.account_types, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, modules.stream().map(m -> args(m, now)).toList());
    }

    private Object[] args(NewModule m, OffsetDateTime now) {
        return BaseColumns.concat(new Object[]{
                m.getId(), m.getName(), m.getModuleSlug(), m.getModuleType(),
                m.getIsAuthorityMatrixEnabled(), m.getIsLimitEnabled(), m.getAccessType(),
                toJsonArray(m.getAccountTypes())}, BaseColumns.args(m, now));
    }

    static String toJsonArray(Set<String> values) {
        return values.stream()
                .map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }
}
