package io.visionbank.preprod.filemanagement.db;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/** Data-only facade over the file-management DB: SELECT / INSERT / UPDATE. No DDL, no DELETE/TRUNCATE. */
public class DestinationDb {

    private final JdbcTemplate jdbc;

    public DestinationDb(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        SqlGuard.requireDataWriteOnly(sql);
        return jdbc.query(sql, mapper, args);
    }

    public int update(String sql, Object... args) {
        SqlGuard.requireDataWriteOnly(sql);
        return jdbc.update(sql, args);
    }
}
