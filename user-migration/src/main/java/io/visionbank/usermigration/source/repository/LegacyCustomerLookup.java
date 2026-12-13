package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyCustomer;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.uuid;

/** SELECT-only: finds the legacy CUS_CUSTOMER id(s) for a CIF (stored in rim_no). */
@Component
public class LegacyCustomerLookup {

    private final SourceDb db;

    public LegacyCustomerLookup(SourceDb db) {
        this.db = db;
    }

    /** Empty if the CIF is unknown; more than one id means the CIF is duplicated in the legacy DB. */
    public List<UUID> findIdsByCif(String cif) {
        return db.query("SELECT id FROM " + LegacyCustomer.TABLE + " WHERE rim_no = ?",
                (rs, i) -> uuid(rs, "id"), cif);
    }
}
