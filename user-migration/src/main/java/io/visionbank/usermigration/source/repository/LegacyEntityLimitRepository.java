package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyEntityLimit;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * SELECT-only: bank limits (ENT_GLOBAL_LIMIT) and corporate limits (ENT_CORPORATE_LIMIT). Both carry the module id
 * directly; it is joined to ENT_MODULE for the slug. LEFT JOIN so rows with an unknown module can be reported.
 * Soft-deleted rows are ignored.
 */
@Component
public class LegacyEntityLimitRepository {

    private static final String SELECT = "SELECT g.id AS id, m.slug AS module_slug, g.min_limit AS min_limit, "
            + "g.max_limit AS max_limit, g.transaction_limit AS transaction_limit, "
            + "g.max_allowed_transactions AS max_allowed_transactions, g.created_on AS created_on ";

    private final SourceDb db;

    public LegacyEntityLimitRepository(SourceDb db) {
        this.db = db;
    }

    /** The bank-wide limits. */
    public List<LegacyEntityLimit> findBankLimits() {
        return db.query(SELECT + "FROM ENT_GLOBAL_LIMIT g LEFT JOIN ENT_MODULE m ON m.id = g.module_id "
                + "WHERE g.deleted_on IS NULL", LegacyEntityLimit.ROW_MAPPER);
    }

    /** The limits of one customer (CUS_CUSTOMER.id). */
    public List<LegacyEntityLimit> findCorporateLimits(UUID customerId) {
        return db.query(SELECT + "FROM ENT_CORPORATE_LIMIT g LEFT JOIN ENT_MODULE m ON m.id = g.module_id "
                        + "WHERE g.customer_id = CAST(? AS uniqueidentifier) AND g.deleted_on IS NULL",
                LegacyEntityLimit.ROW_MAPPER, customerId.toString());
    }
}
