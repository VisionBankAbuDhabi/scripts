package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewPermissionUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Writes {@code permission_unit} in the ENTITLEMENTS DB (override with {@code migration.permission-unit.table}).
 * Upsert on id, INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewPermissionUnitRepository {

    private final DestinationDb db;
    private final String table;

    public NewPermissionUnitRepository(@Qualifier("entitlementsDb") DestinationDb db,
                                       @Value("${migration.permission-unit.table:permission_unit}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public void upsertAll(List<NewPermissionUnit> rows) {
        String sql = "INSERT INTO " + table + " (id, user_id, cif, module_id, permission, account_number, "
                + "has_all_account_access, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET user_id = EXCLUDED.user_id, cif = EXCLUDED.cif, "
                + "module_id = EXCLUDED.module_id, permission = EXCLUDED.permission, "
                + "account_number = EXCLUDED.account_number, "
                + "has_all_account_access = EXCLUDED.has_all_account_access, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getUserId(), r.getCif(), r.getModuleId(), r.getPermission(),
                        r.getAccountNumber(), r.getHasAllAccountAccess()},
                BaseColumns.args(r, now))).toList());
    }
}
