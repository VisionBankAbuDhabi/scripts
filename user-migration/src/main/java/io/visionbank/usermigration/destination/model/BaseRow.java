package io.visionbank.usermigration.destination.model;

import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.Instant;

/**
 * The entitlement service's {@code BaseEntity} audit columns, shared by every row POJO written to the
 * entitlements DB. Null audit values are filled in by the repository when writing.
 */
@Data
@SuperBuilder
@NoArgsConstructor
public abstract class BaseRow {

    @Builder.Default
    private Boolean isActive = true;
    @Builder.Default
    private Boolean isDeleted = false;
    private Instant createdAt;
    private String createdBy;
    private Instant updatedAt;
    private String updatedBy;
    private String deletedBy;
}
