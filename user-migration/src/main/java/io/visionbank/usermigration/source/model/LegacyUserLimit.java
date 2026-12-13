package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.decimal;
import static io.visionbank.usermigration.db.RowReaders.offsetDateTime;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/**
 * One limit of one user on one module, flattened from ENT_USER_LIMIT_DETAIL through ENT_USER_LIMIT,
 * ENT_USER_ACCESS_PROFILE, ENT_MODULE_PERMISSION and ENT_MODULE. Amounts are bigint in the source and kept as is.
 * moduleSlug is null when the detail row's permission or module cannot be resolved.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyUserLimit implements LegacyLimitRow {

    private UUID userId;
    private UUID detailId;
    private String moduleSlug;
    /** Lower bound of the daily range. */
    private BigDecimal minLimit;
    /** Upper bound of the daily total. */
    private BigDecimal maxLimit;
    /** Ceiling of a single transaction. */
    private BigDecimal transactionLimit;
    /** Daily transaction count. */
    private BigDecimal maxAllowedTransactions;
    private OffsetDateTime createdOn;

    public static final RowMapper<LegacyUserLimit> ROW_MAPPER = (rs, i) -> LegacyUserLimit.builder()
            .userId(uuid(rs, "user_id"))
            .detailId(uuid(rs, "detail_id"))
            .moduleSlug(rs.getString("module_slug"))
            .minLimit(decimal(rs, "min_limit"))
            .maxLimit(decimal(rs, "max_limit"))
            .transactionLimit(decimal(rs, "transaction_limit"))
            .maxAllowedTransactions(decimal(rs, "max_allowed_transactions"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .build();
}
