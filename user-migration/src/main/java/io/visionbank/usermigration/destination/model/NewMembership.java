package io.visionbank.usermigration.destination.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A row of the IDENTITY DB's {@code membership} (MembershipEntity): one per (cif, user). Key: (cif, customerRef). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NewMembership {

    private String cif;
    private UUID customerRef;
    /** The readable user id (customer_identity.user_id). */
    private String userId;
    /** text[]; never null. */
    @Builder.Default
    private List<String> roles = List.of();
    /** PENDING_ACTIVATION | ACTIVE | SUSPENDED | REVOKED */
    private String state;
    /** BANK_ONBOARDING (only value for now). */
    @Builder.Default
    private String approvalSource = "BANK_ONBOARDING";
    private String proposedBy;
    private Instant proposedAt;
    private Instant activatedAt;
    private Instant suspendedAt;
    private String suspendedBy;
    private String suspensionReason;
    /** Set when the membership is soft-deleted. */
    private Instant deletedAt;
    private String deletedBy;
}
