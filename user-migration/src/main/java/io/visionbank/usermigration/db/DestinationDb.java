package io.visionbank.usermigration.db;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Data-only facade over one of the new Postgres DBs (there are two: "entitlements" and "identity"):
 * INSERT / UPDATE (and SELECT for lookups). No DDL, no DELETE/TRUNCATE can be issued through it.
 * <p>
 * In dry-run mode every write is skipped (logged, and exported to CSV when a {@link DryRunCsvSink} is set), so a
 * step can never write by accident when {@code --dry-run} is set. Reads still run.
 */
@Slf4j
public class DestinationDb {

    private final String name;
    private final JdbcTemplate jdbc;
    private volatile boolean dryRun;
    private volatile DryRunCsvSink dryRunSink;
    /** Dry run only: rows a step "would have written", by table, so later steps can see them (nothing is in the DB). */
    private final Map<String, Map<UUID, Object>> dryRunRows = new HashMap<>();

    public DestinationDb(String name, JdbcTemplate jdbc) {
        this.name = name;
        this.jdbc = jdbc;
    }

    /** "entitlements" or "identity"; used in logs and error messages. */
    public String getName() {
        return name;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
        synchronized (dryRunRows) {
            dryRunRows.clear();   // every run starts with a clean slate
        }
    }

    /** Dry run only: remember a row a step would have written, so a later step in the same run can find it. */
    public void rememberDryRunRow(String table, UUID id, Object row) {
        if (dryRun) {
            synchronized (dryRunRows) {
                dryRunRows.computeIfAbsent(table, t -> new LinkedHashMap<>()).put(id, row);
            }
        }
    }

    /** The rows remembered for a table in this dry run (empty outside a dry run). */
    @SuppressWarnings("unchecked")
    public <T> Map<UUID, T> dryRunRows(String table) {
        synchronized (dryRunRows) {
            return new LinkedHashMap<>((Map<UUID, T>) (Map<UUID, ?>) dryRunRows.getOrDefault(table, Map.of()));
        }
    }

    /** In dry-run mode, rows that would be inserted are written to CSV files through this sink instead. */
    public void setDryRunSink(DryRunCsvSink sink) {
        this.dryRunSink = sink;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        SqlGuard.requireDataWriteOnly(sql);
        return jdbc.query(sql, mapper, args);
    }

    public int update(String sql, Object... args) {
        SqlGuard.requireDataWriteOnly(sql);
        if (dryRun) {
            log.debug("[dry-run][{}] skipped write: {}", name, sql);
            return 0;
        }
        return jdbc.update(sql, args);
    }

    public int[] batchUpdate(String sql, List<Object[]> batchArgs) {
        SqlGuard.requireDataWriteOnly(sql);
        if (dryRun) {
            log.debug("[dry-run][{}] skipped batch write of {} rows: {}", name, batchArgs.size(), sql);
            if (dryRunSink != null) {
                dryRunSink.record(name, sql, batchArgs);
            }
            return new int[batchArgs.size()];
        }
        return jdbc.batchUpdate(sql, batchArgs);
    }
}
