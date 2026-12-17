package io.visionbank.usermigration.db;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.function.Consumer;

/**
 * Read-only facade over the legacy MSSQL DB. The raw {@link JdbcTemplate} is private on purpose:
 * the only operations available are SELECT queries, so no update/delete can be issued from migration code.
 */
public class SourceDb {

    private static final int FETCH_SIZE = 1000;

    private final JdbcTemplate jdbc;

    public SourceDb(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.jdbc.setFetchSize(FETCH_SIZE);
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        SqlGuard.requireReadOnly(sql);
        return jdbc.query(sql, mapper, args);
    }

    /** Streams rows one by one (cursor-style), for tables too big to hold in memory. */
    public <T> void forEach(String sql, RowMapper<T> mapper, Consumer<T> consumer, Object... args) {
        SqlGuard.requireReadOnly(sql);
        int[] rowNum = {0};
        jdbc.query(sql, (RowCallbackHandler) rs -> consumer.accept(mapper.mapRow(rs, rowNum[0]++)), args);
    }
}
