package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.UUID;

/**
 * SELECT-only, keyset-paged reader for one legacy table keyed by a uniqueidentifier {@code id}.
 * <p>
 * Paging is {@code WHERE id > :lastId ORDER BY id}. MSSQL sorts uniqueidentifier in its own order (not the
 * same as {@link UUID#compareTo}), so never compare ids in Java: just persist the last id of a page as the
 * checkpoint and pass it back for the next page.
 */
abstract class LegacyTableReader<T> {

    /** Smallest value for the first page: ids are never all zeros. */
    private static final String START = "00000000-0000-0000-0000-000000000000";

    private final SourceDb db;
    private final String table;
    private final String pageSql;
    private final RowMapper<T> mapper;

    LegacyTableReader(SourceDb db, String table, String columns, RowMapper<T> mapper) {
        this.db = db;
        this.table = table;
        this.mapper = mapper;
        this.pageSql = "SELECT TOP (?) " + columns + " FROM " + table
                + " WHERE id > CAST(? AS uniqueidentifier) ORDER BY id";
    }

    public long count() {
        Long n = db.query("SELECT COUNT_BIG(*) FROM " + table, (rs, i) -> rs.getLong(1)).get(0);
        return n == null ? 0 : n;
    }

    /** Next page of at most {@code limit} rows after {@code afterId} (null for the first page). */
    public List<T> findPage(UUID afterId, int limit) {
        return db.query(pageSql, mapper, limit, afterId == null ? START : afterId.toString());
    }

    /** Id of a row; the last row of a page is the next checkpoint. */
    public abstract UUID idOf(T row);
}
