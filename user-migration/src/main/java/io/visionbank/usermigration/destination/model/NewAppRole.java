package io.visionbank.usermigration.destination.model;

import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of the new entitlements DB's {@code app_role} table (the {@code AppRole} entity). */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewAppRole extends BaseRow {

    private UUID id;
    private String name;
    /** RoleType enum name (stored as a string). */
    private String type;
    /** Null for the bank's own catalogue (default/template roles). */
    private String cif;
    private UUID templateRoleId;
    @Builder.Default
    private String status = "ACTIVE";

    /** True for the bank's own catalogue: visible to all, editable by none. */
    public boolean isTemplate() {
        return cif == null;
    }

    /** Deterministic id from (cif, name), so reruns and other steps hit the same row. */
    public static UUID derivedId(String cif, String name) {
        return UUID.nameUUIDFromBytes(("approle:" + (cif == null ? "" : cif) + ":" + name).getBytes(StandardCharsets.UTF_8));
    }
}
