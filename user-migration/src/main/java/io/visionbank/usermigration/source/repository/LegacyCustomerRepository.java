package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyCustomer;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** SELECT-only reader for {@link LegacyCustomer#TABLE}. */
@Component
public class LegacyCustomerRepository extends LegacyTableReader<LegacyCustomer> {

    public LegacyCustomerRepository(SourceDb db) {
        super(db, LegacyCustomer.TABLE, LegacyCustomer.COLUMNS, LegacyCustomer.ROW_MAPPER);
    }

    @Override
    public UUID idOf(LegacyCustomer row) {
        return row.getId();
    }
}
