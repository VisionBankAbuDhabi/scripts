package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.jdbc.core.RowMapper;

import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.uuid;

/** One approver slot of a scenario: ANY (customer table), ROLE (group table) or USER (user table), at a level. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyAuthApprover {

    private UUID scenarioId;
    /** ANY, ROLE or USER. */
    private String authorityType;
    private long level;
    /** The customer id (ANY), legacy role id (ROLE) or legacy user id (USER). */
    private UUID entityId;

    public static final RowMapper<LegacyAuthApprover> ROW_MAPPER = (rs, i) -> LegacyAuthApprover.builder()
            .scenarioId(uuid(rs, "scenario_id"))
            .authorityType(rs.getString("authority_type"))
            .level(rs.getLong("level"))
            .entityId(uuid(rs, "entity_id"))
            .build();
}
