package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyUserLimit;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * SELECT-only: the legacy limits of every user of one customer. ENT_USER_LIMIT belongs to a user access profile
 * (ENT_USER_ACCESS_PROFILE.user_id); its ENT_USER_LIMIT_DETAIL rows each carry a module_permission_id, which leads
 * to the module (ENT_MODULE_PERMISSION.module_id, ENT_MODULE.slug). Soft-deleted rows are ignored. LEFT JOINs keep
 * details whose module cannot be resolved, so they can be reported instead of vanishing.
 */
@Component
public class LegacyUserLimitRepository {

    private final SourceDb db;

    public LegacyUserLimitRepository(SourceDb db) {
        this.db = db;
    }

    /** Limits of the users of one customer (CUS_CUSTOMER.id). */
    public List<LegacyUserLimit> findByCustomerId(UUID customerId) {
        return db.query("SELECT p.user_id AS user_id, d.id AS detail_id, m.slug AS module_slug, "
                        + "d.min_limit AS min_limit, d.max_limit AS max_limit, d.transaction_limit AS transaction_limit, "
                        + "d.max_allowed_transactions AS max_allowed_transactions, d.created_on AS created_on "
                        + "FROM ENT_USER_LIMIT l "
                        + "JOIN ENT_USER_ACCESS_PROFILE p ON p.id = l.user_access_profile_id "
                        + "JOIN ENT_USER_LIMIT_DETAIL d ON d.uap_limit_id = l.id "
                        + "LEFT JOIN ENT_MODULE_PERMISSION mp ON mp.id = d.module_permission_id "
                        + "LEFT JOIN ENT_MODULE m ON m.id = mp.module_id "
                        + "WHERE COALESCE(l.customer_id, p.customer_id) = CAST(? AS uniqueidentifier) "
                        + "AND l.deleted_on IS NULL AND p.deleted_on IS NULL AND d.deleted_on IS NULL",
                LegacyUserLimit.ROW_MAPPER, customerId.toString());
    }
}
