package io.visionbank.usermigration.destination.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A row of the IDENTITY DB's {@code customer_identity} (CustomerIdentityEntity): one per migrated user.
 * toString prints no personal data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class NewCustomerIdentity {

    @ToString.Include
    private UUID customerRef;
    /** Unique, not null. */
    private byte[] userHandle;
    /** Unique, not null: the readable user id. */
    @ToString.Include
    private String userId;
    private String email;
    private String fullName;
    private String mobileE164;
    /** PROSPECT | PROOFED | ENROLLED | ACTIVE | SUSPENDED | CLOSED */
    @ToString.Include
    private String status;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant emailVerifiedAt;
    private Instant phoneVerifiedAt;
    private Instant lastLoginAt;
    private Instant previousLoginAt;
    private String firstName;
    private String lastName;
    private String gender;
    private String documentNumber;
    private String nationalIdNumber;
    private String nationality;
    private LocalDate issueDate;
    private LocalDate expiryDate;
    private LocalDate dateOfBirth;
}
