package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyUserRole;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** SELECT-only reader for {@link LegacyUserRole#TABLE}. */
@Component
public class LegacyUserRoleRepository extends LegacyTableReader<LegacyUserRole> {

    public LegacyUserRoleRepository(SourceDb db) {
        super(db, LegacyUserRole.TABLE, LegacyUserRole.COLUMNS, LegacyUserRole.ROW_MAPPER);
    }

    @Override
    public UUID idOf(LegacyUserRole row) {
        return row.getId();
    }
}
