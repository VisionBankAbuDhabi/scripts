package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NewModuleRepositoryTest {

    @Test
    void upsertPassesTheSqlGuardAndBindsEveryColumn() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        NewModuleRepository repo = new NewModuleRepository(new DestinationDb("entitlements", jdbc), "module");

        NewModule m = NewModule.builder().id(UUID.randomUUID()).name("Payments")
                .accountTypes(Set.of("a\"b")).build();
        repo.upsertAll(List.of(m));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<Object[]>> args = ArgumentCaptor.forClass(List.class);
        verify(jdbc).batchUpdate(sql.capture(), args.capture());
        assertTrue(sql.getValue().startsWith("INSERT INTO module"));
        Object[] row = args.getValue().get(0);
        assertEquals(15, row.length);
        assertEquals("[\"a\\\"b\"]", row[7]);        // jsonb array, quote escaped
        assertEquals("migration", row[11]);          // created_by defaulted
    }

    @Test
    void rejectsSuspiciousTableName() {
        assertThrows(IllegalArgumentException.class,
                () -> new NewModuleRepository(new DestinationDb("entitlements", mock(JdbcTemplate.class)), "module; DROP TABLE x"));
    }
}
