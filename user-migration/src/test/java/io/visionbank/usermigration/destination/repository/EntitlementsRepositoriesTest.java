package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewAppRole;
import io.visionbank.usermigration.destination.model.NewRoleModulePermission;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** The upsert SQL must pass the destination guard (INSERT/UPDATE only) and bind one argument per column. */
class EntitlementsRepositoriesTest {

    @Test
    @SuppressWarnings("unchecked")
    void roleUpsert() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new NewAppRoleRepository(new DestinationDb("entitlements", jdbc), "app_role").upsertAll(List.of(
                NewAppRole.builder().id(UUID.randomUUID()).name("CSA").type("SYSTEM").build()));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<Object[]>> args = ArgumentCaptor.forClass(List.class);
        verify(jdbc).batchUpdate(sql.capture(), args.capture());
        assertTrue(sql.getValue().startsWith("INSERT INTO app_role"));
        assertEquals(13, args.getValue().get(0).length);          // 6 role columns + 7 audit columns
        assertEquals("ACTIVE", args.getValue().get(0)[5]);
        assertEquals("migration", args.getValue().get(0)[9]);     // created_by defaulted
    }

    @Test
    @SuppressWarnings("unchecked")
    void permissionUpsert() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new NewRoleModulePermissionRepository(new DestinationDb("entitlements", jdbc), "role_module_permission")
                .upsertAll(List.of(NewRoleModulePermission.builder().id(UUID.randomUUID())
                        .roleId(UUID.randomUUID()).moduleId(UUID.randomUUID()).permission((short) 7).build()));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<Object[]>> args = ArgumentCaptor.forClass(List.class);
        verify(jdbc).batchUpdate(sql.capture(), args.capture());
        assertTrue(sql.getValue().startsWith("INSERT INTO role_module_permission"));
        assertEquals(11, args.getValue().get(0).length);          // 4 + 7 audit columns
        assertEquals((short) 7, args.getValue().get(0)[3]);
    }
}
