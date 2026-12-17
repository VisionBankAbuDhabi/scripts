package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewAppLimit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Writes {@code app_limits} in the ENTITLEMENTS DB (override with {@code migration.app-limits.table}).
 * Upsert on id, INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewAppLimitRepository {

    private final DestinationDb db;
    private final String table;

    public NewAppLimitRepository(@Qualifier("entitlementsDb") DestinationDb db,
                                 @Value("${migration.app-limits.table:app_limits}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public void upsertAll(List<NewAppLimit> rows) {
        String sql = "INSERT INTO " + table + " (id, entity_type, entity_id, cif, limit_type, module_id, "
                + "account_number, limit_currency, min_limit, max_limit, max_transactions, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET entity_type = EXCLUDED.entity_type, entity_id = EXCLUDED.entity_id, "
                + "cif = EXCLUDED.cif, limit_type = EXCLUDED.limit_type, module_id = EXCLUDED.module_id, "
                + "account_number = EXCLUDED.account_number, limit_currency = EXCLUDED.limit_currency, "
                + "min_limit = EXCLUDED.min_limit, max_limit = EXCLUDED.max_limit, "
                + "max_transactions = EXCLUDED.max_transactions, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getEntityType(), r.getEntityId(), r.getCif(), r.getLimitType(),
                        r.getModuleId(), r.getAccountNumber(), r.getLimitCurrency(), r.getMinLimit(), r.getMaxLimit(),
                        r.getMaxTransactions()},
                BaseColumns.args(r, now))).toList());
    }
}
