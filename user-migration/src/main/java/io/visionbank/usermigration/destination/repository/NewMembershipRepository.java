package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewMembership;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes {@code membership} in the IDENTITY DB (override the table with {@code migration.membership.table}).
 * Upsert on the composite key (cif, customer_ref). INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewMembershipRepository {

    private final DestinationDb db;
    private final String table;

    public NewMembershipRepository(@Qualifier("identityDb") DestinationDb db,
                                   @Value("${migration.membership.table:membership}") String table) {
        this.db = db;
        this.table = BaseColumns.requireTable(table);
    }

    public void upsertAll(List<NewMembership> rows) {
        String sql = "INSERT INTO " + table + " (cif, customer_ref, user_id, roles, state, approval_source, "
                + "proposed_by, proposed_at, activated_at, suspended_at, suspended_by, suspension_reason, "
                + "deleted_at, deleted_by) "
                + "VALUES (?, ?, ?, CAST(? AS text[]), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT (cif, customer_ref) DO UPDATE SET user_id = EXCLUDED.user_id, roles = EXCLUDED.roles, "
                + "state = EXCLUDED.state, approval_source = EXCLUDED.approval_source, "
                + "activated_at = EXCLUDED.activated_at, suspended_at = EXCLUDED.suspended_at, "
                + "suspended_by = EXCLUDED.suspended_by, suspension_reason = EXCLUDED.suspension_reason, "
                + "deleted_at = EXCLUDED.deleted_at, deleted_by = EXCLUDED.deleted_by";
        db.batchUpdate(sql, rows.stream().map(m -> new Object[]{
                m.getCif(), m.getCustomerRef(), m.getUserId(), toArrayLiteral(m.getRoles()), m.getState(),
                m.getApprovalSource(), m.getProposedBy(), BaseColumns.at(m.getProposedAt()),
                BaseColumns.at(m.getActivatedAt()), BaseColumns.at(m.getSuspendedAt()), m.getSuspendedBy(),
                m.getSuspensionReason(), BaseColumns.at(m.getDeletedAt()), m.getDeletedBy()}).toList());
    }

    /** Postgres text[] literal, e.g. {"a","b"}; quotes and backslashes escaped. */
    static String toArrayLiteral(List<String> values) {
        return values.stream()
                .map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }
}
