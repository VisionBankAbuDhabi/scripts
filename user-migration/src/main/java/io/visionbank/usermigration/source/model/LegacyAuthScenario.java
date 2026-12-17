package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.decimal;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/** A row of ENT_AUTHORITY_MATRIX_SCENARIO (one amount band of a customer and module), with the module slug resolved. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyAuthScenario {

    private UUID id;
    private String moduleSlug;
    private BigDecimal minLimit;
    private BigDecimal maxLimit;
    /** SEQUENTIAL or PARALLEL. */
    private String authHierarchy;

    public static final RowMapper<LegacyAuthScenario> ROW_MAPPER = (rs, i) -> LegacyAuthScenario.builder()
            .id(uuid(rs, "id"))
            .moduleSlug(rs.getString("module_slug"))
            .minLimit(decimal(rs, "min_limit"))
            .maxLimit(decimal(rs, "max_limit"))
            .authHierarchy(rs.getString("auth_hierarchy"))
            .build();
}
