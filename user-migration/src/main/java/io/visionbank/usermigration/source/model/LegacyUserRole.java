package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.jdbc.core.RowMapper;

import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.uuid;

/** Row of legacy table ENT_USER_ROLE (user -> role link). userId / roleId are nullable in the source. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyUserRole {

    public static final String TABLE = "ENT_USER_ROLE";

    private UUID id;
    private UUID userId;
    private UUID roleId;

    public static final String COLUMNS = String.join(", ", "id", "user_id", "role_id");

    public static final RowMapper<LegacyUserRole> ROW_MAPPER = (rs, i) -> LegacyUserRole.builder()
            .id(uuid(rs, "id"))
            .userId(uuid(rs, "user_id"))
            .roleId(uuid(rs, "role_id"))
            .build();
}
