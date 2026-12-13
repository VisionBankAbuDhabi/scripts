package io.visionbank.usermigration.destination.model;

import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A row of the new entitlements DB's module table (the {@code Module} entity plus BaseEntity audit columns).
 * Plain data holder (no JPA).
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewModule extends BaseRow {

    private UUID id;
    private String name;
    private String moduleSlug;
    /** Never null: unclassified is "other". */
    @Builder.Default
    private String moduleType = "other";
    @Builder.Default
    private Boolean isAuthorityMatrixEnabled = false;
    @Builder.Default
    private Boolean isLimitEnabled = false;
    /** Never null: "account" is the default. */
    @Builder.Default
    private String accessType = "account";
    /** Stored as a jsonb array. */
    @Builder.Default
    private Set<String> accountTypes = new LinkedHashSet<>();
}
