package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyUser;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** SELECT-only: the legacy ENT_USER rows linked to a customer (CUS_CUSTOMER.id) through ENT_USER_CUSTOMER. */
@Component
public class LegacyUserRepository {

    private final SourceDb db;

    public LegacyUserRepository(SourceDb db) {
        this.db = db;
    }

    /** Emails (as stored, may be null) of the given legacy users; users that do not exist are absent. */
    public java.util.Map<UUID, String> findEmailsByIds(java.util.Collection<UUID> ids) {
        java.util.Map<UUID, String> out = new java.util.HashMap<>();
        List<UUID> all = new java.util.ArrayList<>(ids);
        for (int from = 0; from < all.size(); from += 500) {
            List<UUID> chunk = all.subList(from, Math.min(from + 500, all.size()));
            String marks = String.join(", ", java.util.Collections.nCopies(chunk.size(), "CAST(? AS uniqueidentifier)"));
            db.query("SELECT id, email FROM " + LegacyUser.TABLE + " WHERE id IN (" + marks + ")", (rs, i) -> {
                out.put(UUID.fromString(rs.getString("id")), rs.getString("email"));
                return null;
            }, chunk.stream().map(UUID::toString).toArray());
        }
        return out;
    }

    /** Ids of every legacy user (read only). Used to tell identities created by this migration from other ones. */
    public java.util.Set<UUID> findAllIds() {
        return new java.util.HashSet<>(db.query("SELECT id FROM " + LegacyUser.TABLE,
                (rs, i) -> UUID.fromString(rs.getString("id"))));
    }

    /** Distinct users of one customer; soft-deleted ones are included (the mapping decides what to do). */
    public List<LegacyUser> findByCustomerId(UUID customerId) {
        return db.query("SELECT DISTINCT " + LegacyUser.COLUMNS + " FROM " + LegacyUser.TABLE + " u "
                        + "JOIN ENT_USER_CUSTOMER eu ON u.id = eu.user_id "
                        + "WHERE eu.customer_id = CAST(? AS uniqueidentifier)",
                LegacyUser.ROW_MAPPER, customerId.toString());
    }
}
