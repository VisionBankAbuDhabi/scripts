package io.visionbank.usermigration.source.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The common shape of a legacy limit (user, corporate or bank/global): one module's daily and per-transaction
 * values in a single row. Amounts are bigint in the source, whole currency units.
 */
public interface LegacyLimitRow {

    /** Id of the legacy row (used in problem reports). */
    UUID getDetailId();

    /** Slug of the legacy module; null if it cannot be resolved. */
    String getModuleSlug();

    /** Lower bound of the daily range. */
    BigDecimal getMinLimit();

    /** Upper bound of the daily total. */
    BigDecimal getMaxLimit();

    /** Ceiling of a single transaction. */
    BigDecimal getTransactionLimit();

    /** Daily transaction count. */
    BigDecimal getMaxAllowedTransactions();

    OffsetDateTime getCreatedOn();
}
