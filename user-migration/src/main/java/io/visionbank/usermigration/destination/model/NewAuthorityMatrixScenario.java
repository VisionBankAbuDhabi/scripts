package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of {@code authority_matrix_scenario}: one amount band of a matrix and its approval chain. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewAuthorityMatrixScenario extends BaseRow {

    private UUID id;
    private UUID authorityMatrixId;
    private BigDecimal minLimit;
    /** Null means open-ended: the top band. */
    private BigDecimal maxLimit;
    private String limitCurrency;
    /** "sequential" or "parallel"; null if the legacy value is not one of them. */
    private String approvalHierarchyType;
    private Short requiredApprovals;
    private Short totalApprovalLevels;

    /** Deterministic id from the legacy scenario id. */
    public static UUID derivedId(UUID legacyScenarioId) {
        return UUID.nameUUIDFromBytes(("authscenario:" + legacyScenarioId).getBytes(StandardCharsets.UTF_8));
    }
}
