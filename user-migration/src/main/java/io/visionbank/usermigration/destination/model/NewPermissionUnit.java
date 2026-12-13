package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * A row of the ENTITLEMENTS DB's {@code permission_unit}: what a user may do on a module, optionally narrowed to
 * one account. accountNumber null means all accounts.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewPermissionUnit extends BaseRow {

    private UUID id;
    /** The user's customer_ref in the identity DB. */
    private UUID userId;
    private String cif;
    private UUID moduleId;
    /** Bitmask: 1 view, 2 initiate, 4 approve. */
    private short permission;
    private String accountNumber;
    private Boolean hasAllAccountAccess;

    /** Deterministic id from (user, cif, module, account): a rerun updates the same row. */
    public static UUID derivedId(UUID userId, String cif, UUID moduleId, String accountNumber) {
        return UUID.nameUUIDFromBytes(("pu:" + userId + ":" + cif + ":" + moduleId + ":"
                + (accountNumber == null ? "" : accountNumber)).getBytes(StandardCharsets.UTF_8));
    }
}
