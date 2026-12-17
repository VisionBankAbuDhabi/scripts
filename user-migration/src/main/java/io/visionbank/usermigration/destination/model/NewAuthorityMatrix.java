package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of the ENTITLEMENTS DB's {@code authority_matrix}: one per (cif, module). */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewAuthorityMatrix extends BaseRow {

    private UUID id;
    private UUID moduleId;
    private String cif;

    /** Deterministic id: a rerun updates the same row. */
    public static UUID derivedId(String cif, UUID moduleId) {
        return UUID.nameUUIDFromBytes(("authmatrix:" + cif + ":" + moduleId).getBytes(StandardCharsets.UTF_8));
    }
}
