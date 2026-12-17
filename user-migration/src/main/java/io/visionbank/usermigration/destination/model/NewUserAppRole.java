package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of the ENTITLEMENTS DB's {@code user_app_role}: a user's role at a corporate. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewUserAppRole extends BaseRow {

    private UUID id;
    /** The user's customer_ref in the identity DB. */
    private UUID userId;
    private String cifId;
    private UUID appRoleId;

    /** Deterministic id from (user, cif): a rerun updates the same row (e.g. if the role changed). */
    public static UUID derivedId(UUID userId, String cifId) {
        return UUID.nameUUIDFromBytes(("uar:" + userId + ":" + cifId).getBytes(StandardCharsets.UTF_8));
    }
}
