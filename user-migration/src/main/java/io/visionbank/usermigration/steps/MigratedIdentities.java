package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.repository.NewCustomerIdentityRepository;
import io.visionbank.usermigration.source.repository.LegacyUserRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Which identities this migration created. The identity table does not record that, but the migration sets
 * customer_ref to the legacy user id, so an identity whose customer_ref is a legacy user id is one of ours; any other
 * identity is never matched.
 */
final class MigratedIdentities {

    private MigratedIdentities() {
    }

    /** Email (lower case) -> customer_ref of an identity created by this migration. The lowest ref wins a tie. */
    static Map<String, UUID> emailIndex(NewCustomerIdentityRepository identities, LegacyUserRepository users) {
        Set<UUID> legacyUserIds = users.findAllIds();
        Map<String, UUID> out = new HashMap<>();
        identities.findEmailsByCustomerRef().forEach((ref, email) -> {
            if (legacyUserIds.contains(ref)) {
                out.merge(email, ref, (a, b) -> a.toString().compareTo(b.toString()) <= 0 ? a : b);
            }
        });
        return out;
    }
}
