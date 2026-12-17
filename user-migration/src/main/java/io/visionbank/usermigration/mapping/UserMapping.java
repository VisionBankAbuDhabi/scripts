package io.visionbank.usermigration.mapping;

import io.visionbank.usermigration.destination.model.NewCustomerIdentity;
import io.visionbank.usermigration.destination.model.NewMembership;
import io.visionbank.usermigration.input.NationalityFileReader;
import io.visionbank.usermigration.source.model.LegacyUser;
import io.visionbank.usermigration.source.model.LegacyUserCustomer;
import io.visionbank.usermigration.steps.UserMigrationSettings;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Pure mapping from legacy rows to the new identity-DB rows. No I/O, no logging of personal data.
 *
 * <p>Status mapping (see {@link UserMigrationSettings} for the legacy vocabulary):
 * <pre>
 * legacy situation                      customer_identity.status   membership.state
 * active user                           ACTIVE                     ACTIVE (+ activated_at)
 * invited / never logged in             PROSPECT                   PENDING_ACTIVATION
 * suspended at this cif only            ACTIVE                     SUSPENDED
 * blocked everywhere (or user deleted)  SUSPENDED                  SUSPENDED
 * locked after failed attempts          ACTIVE                     LOCKED
 * deleted at this cif                   ACTIVE                     DELETED (+ deleted_at/by)
 * </pre>
 */
public final class UserMapping {

    private enum Kind { ACTIVE, PENDING, OTHER }

    private UserMapping() {
    }

    // ---- ids ---------------------------------------------------------------------------------------------

    /** The new customer_ref: a copy of the legacy user id, so reruns and multi-CIF users resolve to one row. */
    public static UUID customerRef(UUID legacyUserId) {
        return legacyUserId;
    }

    // ---- validation --------------------------------------------------------------------------------------

    /** Why this user cannot be migrated (customer_identity needs a full name), or null if it can. A missing email is not a reason. */
    public static String rejectReason(LegacyUser u) {
        if (blank(fullName(u))) {
            return "no name";
        }
        return null;
    }

    // ---- status ------------------------------------------------------------------------------------------

    /** Lower-case, trimmed legacy status, for reporting distinct values; "(none)" when missing. */
    public static String statusLabel(String status) {
        return blank(status) ? "(none)" : status.trim().toLowerCase(Locale.ROOT);
    }

    private static Kind kind(String status) {
        if (blank(status)) {
            return Kind.ACTIVE;
        }
        String s = status.trim().toLowerCase(Locale.ROOT);
        if (UserMigrationSettings.ACTIVE_STATUSES.contains(s)) {
            return Kind.ACTIVE;
        }
        return UserMigrationSettings.PENDING_STATUSES.contains(s) ? Kind.PENDING : Kind.OTHER;
    }

    /** Blocked everywhere: user soft-deleted, or a status that is neither active nor pending. */
    private static boolean blocked(LegacyUser u) {
        return u.isDeleted() || kind(u.getStatus()) == Kind.OTHER;
    }

    /** Invited, never logged in. */
    private static boolean notYetActive(LegacyUser u) {
        return u.getLastLogin() == null || kind(u.getStatus()) == Kind.PENDING;
    }

    public static String identityStatus(LegacyUser u) {
        if (blocked(u)) {
            return "SUSPENDED";
        }
        return notYetActive(u) ? "PROSPECT" : "ACTIVE";
    }

    public static String membershipState(LegacyUser u, LegacyUserCustomer link) {
        if (link.isDeleted()) {
            return "DELETED";
        }
        if (blocked(u)) {
            return "SUSPENDED";
        }
        if (Boolean.TRUE.equals(u.getIsLocked())) {
            return "LOCKED";
        }
        if (kind(link.getApplicationStatus()) == Kind.OTHER) {
            return "SUSPENDED";
        }
        return notYetActive(u) || kind(link.getApplicationStatus()) == Kind.PENDING ? "PENDING_ACTIVATION" : "ACTIVE";
    }

    // ---- rows --------------------------------------------------------------------------------------------

    /**
     * The nationality (countryId) for a passport nationality name, from the nationality master; null if the user has
     * none or the name is not in the master.
     */
    public static String passportNationalityId(LegacyUser u, Map<String, String> nationalities) {
        String name = NationalityFileReader.key(trimmed(u.getPassportNationality()));
        return name == null ? null : nationalities.get(name);
    }

    /** The email as stored and compared: trimmed and lower-cased; null when the user has none. */
    public static String normalisedEmail(LegacyUser u) {
        return blank(u.getEmail()) ? null : u.getEmail().trim().toLowerCase(Locale.ROOT);
    }

    /** An Emirates ID: a value with no letters that starts with 784 (dashes and spaces allowed); else null. */
    static String emiratesId(String nationalId) {
        String v = trimmed(nationalId);
        if (v == null || v.chars().anyMatch(Character::isLetter) || !v.startsWith("784")) {
            return null;
        }
        return v;
    }

    public static NewCustomerIdentity identity(LegacyUser u, UUID customerRef, byte[] userHandle, String userId,
                                               Map<String, String> nationalities) {
        // Passport details, when the legacy user has them, are the document: number (also the national id number),
        // issue and expiry dates, and the nationality as the country's id. Without a passport number the national id
        // number is the legacy national_id only if it is an Emirates ID. The legacy national_id_expiry is not used.
        String passportNo = trimmed(u.getPassportNo());
        String passportNationality = passportNationalityId(u, nationalities);
        boolean hasPassportNationality = !blank(u.getPassportNationality());
        return NewCustomerIdentity.builder()
                .customerRef(customerRef)
                .userHandle(userHandle)
                .userId(userId)
                .email(normalisedEmail(u))
                .fullName(fullName(u))
                .mobileE164(mobileE164(u.getContactNo()))
                .status(identityStatus(u))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .lastLoginAt(u.getLastLogin() == null ? null : u.getLastLogin().toInstant())
                .firstName(firstNameWithMiddle(u))
                .lastName(trimmed(u.getLastName()))
                .gender(gender(u.getGender()))
                .documentNumber(passportNo)
                .nationalIdNumber(passportNo != null ? passportNo : emiratesId(u.getNationalId()))
                .nationality(hasPassportNationality ? passportNationality : trimmed(u.getNationalityId()))
                .issueDate(u.getPassportIssueDate())
                .expiryDate(u.getPassportExpiry())
                .dateOfBirth(u.getDateOfBirth())
                .build();
    }

    public static NewMembership membership(String cif, UUID customerRef, String userId, LegacyUser u,
                                           LegacyUserCustomer link, boolean csa) {
        String state = membershipState(u, link);
        Instant proposedAt = link.getCreatedOn() == null ? Instant.now() : link.getCreatedOn().toInstant();
        NewMembership.NewMembershipBuilder b = NewMembership.builder()
                .cif(cif)
                .customerRef(customerRef)
                .userId(userId)
                .roles(List.of(csa ? UserMigrationSettings.MEMBERSHIP_ROLE_CSA : UserMigrationSettings.MEMBERSHIP_ROLE_OTHER))
                .state(state)
                .proposedBy(blank(link.getCreatedBy()) ? UserMigrationSettings.FALLBACK_ACTOR : link.getCreatedBy().trim())
                .proposedAt(proposedAt);
        switch (state) {
            case "ACTIVE" -> b.activatedAt(proposedAt);
            case "SUSPENDED" -> b.suspendedAt(latest(link, u, proposedAt))
                    .suspendedBy(UserMigrationSettings.FALLBACK_ACTOR)
                    .suspensionReason("Legacy status: " + statusLabel(blocked(u) ? u.getStatus() : link.getApplicationStatus()));
            case "LOCKED" -> b.suspensionReason(trimmed(u.getLockedReason()));
            case "DELETED" -> b.deletedAt(link.getDeletedOn().toInstant())
                    .deletedBy(blank(link.getDeletedBy()) ? UserMigrationSettings.FALLBACK_ACTOR : link.getDeletedBy().trim());
            default -> { }
        }
        return b.build();
    }

    // ---- helpers -----------------------------------------------------------------------------------------

    /** The new service stores M or F; anything else becomes null. */
    public static String gender(String raw) {
        if (blank(raw)) {
            return null;
        }
        char c = Character.toUpperCase(raw.trim().charAt(0));
        return c == 'M' || c == 'F' ? String.valueOf(c) : null;
    }

    /** The new flow has no middle name, so the legacy middle name is stored as part of first_name. */
    public static String firstNameWithMiddle(LegacyUser u) {
        String joined = Stream.of(u.getFirstName(), u.getMiddleName())
                .filter(x -> !blank(x)).map(String::trim).collect(Collectors.joining(" "));
        return joined.isEmpty() ? null : joined;
    }

    /** first_name (with middle name) + last_name; falls back to the legacy user_name. */
    public static String fullName(LegacyUser u) {
        String joined = Stream.of(firstNameWithMiddle(u), u.getLastName())
                .filter(x -> !blank(x)).map(String::trim).collect(Collectors.joining(" "));
        return joined.isEmpty() ? trimmed(u.getUserName()) : joined;
    }

    /**
     * Normalises a legacy number to E.164 as the new DB stores it, e.g. "+971500123203". Handles "+971-512345677",
     * "971-512345677", "00971 51 234 5677", "0512345677", "(+971) 0 51 234 5677" and a bare 9-digit local number.
     * Spaces, dashes, dots and brackets are dropped; the "+" is always added; a leading trunk "0" after the
     * country code is removed. UAE numbers (+971) must have exactly 9 digits after the code, not starting with 0;
     * other countries must be 8 to 15 digits in all. Returns null when it cannot be validated (the column is
     * nullable); the caller counts those.
     */
    public static String mobileE164(String raw) {
        if (blank(raw)) {
            return null;
        }
        String s = raw.trim().replaceAll("[\\s\\-().]", "");
        String cc = UserMigrationSettings.DEFAULT_COUNTRY_CODE;
        String digits;
        if (s.startsWith("+")) {
            digits = s.substring(1);
        } else if (s.startsWith("00")) {
            digits = s.substring(2);
        } else if (s.startsWith("0")) {
            digits = cc + s.substring(1);
        } else if (s.startsWith(cc)) {
            digits = s;
        } else if (s.matches("\\d{9}")) {
            digits = cc + s;
        } else {
            return null;
        }
        if (!digits.matches("\\d+")) {
            return null;
        }
        if (digits.startsWith(cc)) {
            String national = digits.substring(cc.length());
            if (national.startsWith("0")) {
                national = national.substring(1);
            }
            return national.matches("[1-9]\\d{8}") ? "+" + cc + national : null;
        }
        return digits.matches("[1-9]\\d{7,14}") ? "+" + digits : null;
    }

    private static Instant latest(LegacyUserCustomer link, LegacyUser u, Instant fallback) {
        if (link.getUpdatedOn() != null) {
            return link.getUpdatedOn().toInstant();
        }
        return u.getUpdatedOn() != null ? u.getUpdatedOn().toInstant() : fallback;
    }

    private static Instant instant(Instant value) {
        return value == null ? Instant.now() : value;
    }

    private static String trimmed(String s) {
        return blank(s) ? null : s.trim();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
