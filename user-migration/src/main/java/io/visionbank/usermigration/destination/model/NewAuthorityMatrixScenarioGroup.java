package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/** A row of {@code authority_matrix_scenario_group}: the approvers at one level of a scenario. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewAuthorityMatrixScenarioGroup extends BaseRow {

    private UUID id;
    private UUID authorityMatrixScenarioId;
    /** users, roles or any. */
    private String groupType;
    /** User customer_refs for users, role ids for roles; null for any. */
    private List<UUID> groupIds;
    private Short approvalLevel;

    public static UUID derivedId(UUID scenarioId, short level, String groupType) {
        return UUID.nameUUIDFromBytes(("authgroup:" + scenarioId + ":" + level + ":" + groupType)
                .getBytes(StandardCharsets.UTF_8));
    }
}
