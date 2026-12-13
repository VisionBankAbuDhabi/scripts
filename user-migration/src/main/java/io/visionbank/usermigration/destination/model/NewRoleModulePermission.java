package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of the new entitlements DB's {@code role_module_permission} table. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewRoleModulePermission extends BaseRow {

    public static final short VIEW = 1;
    public static final short INITIATE = 2;
    public static final short APPROVE = 4;

    private UUID id;
    private UUID roleId;
    private UUID moduleId;
    /** Bitmask: 1 view, 2 initiate, 4 approve. */
    private short permission;

    /** Deterministic id from (role, module), so reruns and other steps hit the same row. */
    public static UUID derivedId(UUID roleId, UUID moduleId) {
        return UUID.nameUUIDFromBytes(("rmp:" + roleId + ":" + moduleId).getBytes(StandardCharsets.UTF_8));
    }
}
