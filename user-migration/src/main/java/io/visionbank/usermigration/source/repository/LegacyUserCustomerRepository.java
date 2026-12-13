package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyUserCustomer;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** SELECT-only reader for {@link LegacyUserCustomer#TABLE}. */
@Component
public class LegacyUserCustomerRepository extends LegacyTableReader<LegacyUserCustomer> {

    private final SourceDb db;

    public LegacyUserCustomerRepository(SourceDb db) {
        super(db, LegacyUserCustomer.TABLE, LegacyUserCustomer.COLUMNS, LegacyUserCustomer.ROW_MAPPER);
        this.db = db;
    }

    /** All user links of one customer (CUS_CUSTOMER.id), soft-deleted ones included. */
    public List<LegacyUserCustomer> findByCustomerId(UUID customerId) {
        return db.query("SELECT " + LegacyUserCustomer.COLUMNS + " FROM " + LegacyUserCustomer.TABLE
                + " WHERE customer_id = CAST(? AS uniqueidentifier)", LegacyUserCustomer.ROW_MAPPER,
                customerId.toString());
    }

    @Override
    public UUID idOf(LegacyUserCustomer row) {
        return row.getId();
    }
}
