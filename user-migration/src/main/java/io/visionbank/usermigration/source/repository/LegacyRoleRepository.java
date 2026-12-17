package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyRole;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** SELECT-only reader for {@link LegacyRole#TABLE}. */
@Component
public class LegacyRoleRepository extends LegacyTableReader<LegacyRole> {

    public LegacyRoleRepository(SourceDb db) {
        super(db, LegacyRole.TABLE, LegacyRole.COLUMNS, LegacyRole.ROW_MAPPER);
    }

    @Override
    public UUID idOf(LegacyRole row) {
        return row.getId();
    }
}
