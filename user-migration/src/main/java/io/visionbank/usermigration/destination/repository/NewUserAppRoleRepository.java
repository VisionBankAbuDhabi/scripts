package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewUserAppRole;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Writes {@code user_app_role} in the ENTITLEMENTS DB (override with {@code migration.user-app-role.table}).
 * Upsert on id, INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewUserAppRoleRepository {

    private final DestinationDb db;
    private final String table;

    public NewUserAppRoleRepository(@Qualifier("entitlementsDb") DestinationDb db,
                                    @Value("${migration.user-app-role.table:user_app_role}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public void upsertAll(List<NewUserAppRole> rows) {
        String sql = "INSERT INTO " + table + " (id, user_id, cif_id, app_role_id, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET user_id = EXCLUDED.user_id, cif_id = EXCLUDED.cif_id, "
                + "app_role_id = EXCLUDED.app_role_id, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getUserId(), r.getCifId(), r.getAppRoleId()},
                BaseColumns.args(r, now))).toList());
    }
}
