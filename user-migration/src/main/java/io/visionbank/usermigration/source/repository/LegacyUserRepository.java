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
