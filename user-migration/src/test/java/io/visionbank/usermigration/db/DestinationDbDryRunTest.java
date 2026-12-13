package io.visionbank.usermigration.db;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DestinationDbDryRunTest {

    @Test
    void dryRunSkipsWrites() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DestinationDb db = new DestinationDb("entitlements", jdbc);
        db.setDryRun(true);

        assertEquals(0, db.update("UPDATE t SET a = ?", 1));
        assertEquals(2, db.batchUpdate("INSERT INTO t (a) VALUES (?)", List.of(new Object[]{1}, new Object[]{2})).length);

        verify(jdbc, never()).update(anyString(), any(Object[].class));
        verify(jdbc, never()).batchUpdate(anyString(), any(List.class));
    }

    @Test
    void realRunWrites() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        DestinationDb db = new DestinationDb("entitlements", jdbc);

        assertEquals(1, db.update("UPDATE t SET a = ?", 1));
    }
}
