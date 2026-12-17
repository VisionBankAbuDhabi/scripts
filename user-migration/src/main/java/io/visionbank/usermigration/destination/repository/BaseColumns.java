package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.destination.model.BaseRow;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.regex.Pattern;

/** SQL and argument helpers for the BaseEntity audit columns, shared by the entitlements repositories. */
final class BaseColumns {

    static final String COLUMNS = "is_active, is_deleted, created_at, created_by, updated_at, updated_by, deleted_by";
    static final String PLACEHOLDERS = "?, ?, ?, ?, ?, ?, ?";
    /** created_* is never overwritten on a rerun. */
    static final String ON_CONFLICT_SET = "is_active = EXCLUDED.is_active, is_deleted = EXCLUDED.is_deleted, "
            + "deleted_by = EXCLUDED.deleted_by, updated_at = EXCLUDED.updated_at, updated_by = EXCLUDED.updated_by";

    private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final String MIGRATION_ACTOR = "migration";
    /** created_by on every migrated row, so they can be told apart from rows created by the service. */
    static final String CREATED_BY = "migratedvb2";

    private BaseColumns() {
    }

    static String requireTable(String table) {
        if (!TABLE_NAME.matcher(table).matches()) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }
        return table;
    }

    /** Arguments for {@link #COLUMNS}; created_at and updated_at are ALWAYS the migration time (never copied from a file or the legacy DB), created_by is always "migratedvb2", a missing updated_by is "migration". */
    static Object[] args(BaseRow r, OffsetDateTime now) {
        return new Object[]{
                r.getIsActive(), r.getIsDeleted(),
                now,
                CREATED_BY,
                now,
                r.getUpdatedBy() == null ? MIGRATION_ACTOR : r.getUpdatedBy(),
                r.getDeletedBy()};
    }

    /** Instant -> OffsetDateTime (the Postgres driver binds the latter); null stays null. */
    static OffsetDateTime at(java.time.Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    static Object[] concat(Object[] first, Object[] second) {
        Object[] out = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, out, first.length, second.length);
        return out;
    }
}
