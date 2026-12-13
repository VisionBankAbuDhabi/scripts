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

/** A row of ENT_GLOBAL_LIMIT (bank) or ENT_CORPORATE_LIMIT, with the legacy module slug resolved from ENT_MODULE. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyEntityLimit implements LegacyLimitRow {

    /** The legacy row id. */
    private UUID detailId;
    private String moduleSlug;
    private BigDecimal minLimit;
    private BigDecimal maxLimit;
    private BigDecimal transactionLimit;
    private BigDecimal maxAllowedTransactions;
    private OffsetDateTime createdOn;

    public static final RowMapper<LegacyEntityLimit> ROW_MAPPER = (rs, i) -> LegacyEntityLimit.builder()
            .detailId(uuid(rs, "id"))
            .moduleSlug(rs.getString("module_slug"))
            .minLimit(decimal(rs, "min_limit"))
            .maxLimit(decimal(rs, "max_limit"))
            .transactionLimit(decimal(rs, "transaction_limit"))
            .maxAllowedTransactions(decimal(rs, "max_allowed_transactions"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .build();
}
