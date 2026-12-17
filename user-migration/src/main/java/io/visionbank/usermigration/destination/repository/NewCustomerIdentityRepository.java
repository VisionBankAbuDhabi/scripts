package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewCustomerIdentity;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Writes {@code customer_identity} in the IDENTITY DB (override the table with
 * {@code migration.customer-identity.table}). Upsert on customer_ref; created_at and the login timestamps
 * are never overwritten on a rerun. INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewCustomerIdentityRepository {

    private final DestinationDb db;
    private final String table;
    private final String sequence;
    private java.util.concurrent.atomic.AtomicLong preview;

    public NewCustomerIdentityRepository(@Qualifier("identityDb") DestinationDb db,
                                         @Value("${migration.customer-identity.table:customer_identity}") String table,
                                         @Value("${migration.user-id.sequence:user_id_seq}") String sequence) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
        this.sequence = BaseColumns.requireTable(sequence);
    }

    /** Existing identities with an email: lower-cased, trimmed email by customer_ref. */
    public Map<UUID, String> findEmailsByCustomerRef() {
        Map<UUID, String> out = new HashMap<>();
        db.query("SELECT customer_ref, email FROM " + table + " WHERE email IS NOT NULL", (rs, i) -> {
            String email = rs.getString(2).trim().toLowerCase(java.util.Locale.ROOT);
            if (!email.isEmpty()) {
                out.put(rs.getObject(1, UUID.class), email);
            }
            return null;
        });
        // In a dry run, identities written earlier in the same run exist only in memory (see DestinationDb).
        Map<UUID, NewCustomerIdentity> pending = db.dryRunRows(table);
        pending.forEach((ref, identity) -> {
            if (identity.getEmail() == null || identity.getEmail().isBlank()) {
                out.remove(ref);
            } else {
                out.put(ref, identity.getEmail().trim().toLowerCase(java.util.Locale.ROOT));
            }
        });
        return out;
    }

    /** Existing identities: user_id by customer_ref. */
    public Map<UUID, String> findUserIdsByCustomerRef() {
        Map<UUID, String> out = new HashMap<>();
        db.query("SELECT customer_ref, user_id FROM " + table, (rs, i) -> {
            out.put(rs.getObject(1, UUID.class), rs.getString(2));
            return null;
        });
        Map<UUID, NewCustomerIdentity> pending = db.dryRunRows(table);
        pending.forEach((ref, identity) -> out.put(ref, identity.getUserId()));
        return out;
    }

    /**
     * Next readable user id, in the service's format: "U-" + sequence value zero-padded to 6 digits.
     * In a dry run the sequence is NOT advanced: the next value is read once (last_value) and counted up in memory,
     * so the exported CSV shows the ids a real run would assign, if nobody else uses the sequence meanwhile.
     */
    public String nextUserId() {
        if (db.isDryRun()) {
            return String.format("U-%06d", previewCounter().incrementAndGet());
        }
        long n = db.query("SELECT nextval('" + sequence + "')", (rs, i) -> rs.getLong(1)).get(0);
        return String.format("U-%06d", n);
    }

    private java.util.concurrent.atomic.AtomicLong previewCounter() {
        if (preview == null) {
            long last = db.query("SELECT CASE WHEN is_called THEN last_value ELSE last_value - 1 END FROM " + sequence,
                    (rs, i) -> rs.getLong(1)).get(0);
            preview = new java.util.concurrent.atomic.AtomicLong(last);
        }
        return preview;
    }

    public void upsertAll(List<NewCustomerIdentity> rows) {
        rows.forEach(r -> db.rememberDryRunRow(table, r.getCustomerRef(), r));
        String sql = "INSERT INTO " + table + " (customer_ref, user_handle, user_id, email, full_name, mobile_e164, "
                + "status, created_at, updated_at, email_verified_at, phone_verified_at, last_login_at, "
                + "previous_login_at, first_name, last_name, gender, document_number, national_id_number, "
                + "nationality, issue_date, expiry_date, date_of_birth) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT (customer_ref) DO UPDATE SET email = EXCLUDED.email, full_name = EXCLUDED.full_name, "
                + "mobile_e164 = EXCLUDED.mobile_e164, status = EXCLUDED.status, updated_at = EXCLUDED.updated_at, "
                + "email_verified_at = EXCLUDED.email_verified_at, phone_verified_at = EXCLUDED.phone_verified_at, "
                + "first_name = EXCLUDED.first_name, last_name = EXCLUDED.last_name, gender = EXCLUDED.gender, "
                + "document_number = EXCLUDED.document_number, national_id_number = EXCLUDED.national_id_number, "
                + "nationality = EXCLUDED.nationality, issue_date = EXCLUDED.issue_date, "
                + "expiry_date = EXCLUDED.expiry_date, date_of_birth = EXCLUDED.date_of_birth";
        db.batchUpdate(sql, rows.stream().map(r -> new Object[]{
                r.getCustomerRef(), r.getUserHandle(), r.getUserId(), r.getEmail(), r.getFullName(),
                r.getMobileE164(), r.getStatus(), BaseColumns.at(r.getCreatedAt()), BaseColumns.at(r.getUpdatedAt()),
                BaseColumns.at(r.getEmailVerifiedAt()), BaseColumns.at(r.getPhoneVerifiedAt()),
                BaseColumns.at(r.getLastLoginAt()), BaseColumns.at(r.getPreviousLoginAt()),
                r.getFirstName(), r.getLastName(), r.getGender(), r.getDocumentNumber(), r.getNationalIdNumber(),
                r.getNationality(), r.getIssueDate(), r.getExpiryDate(), r.getDateOfBirth()}).toList());
    }
}
