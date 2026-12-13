package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewRoleModulePermission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RolePermissionFileReaderTest {

    private static final UUID CSA = UUID.randomUUID();
    private static final UUID ADMIN_A = UUID.randomUUID();
    private static final UUID ADMIN_B = UUID.randomUUID();
    private static final UUID PAYMENTS = UUID.randomUUID();
    private static final UUID CARDS = UUID.randomUUID();

    private final References refs = new References(
            Set.of(CSA, ADMIN_A, ADMIN_B),
            Map.of("csa", Set.of(CSA), "admin", Set.of(ADMIN_A, ADMIN_B)),
            Set.of(PAYMENTS, CARDS),
            Map.of("payments", PAYMENTS, "cards", CARDS));

    @TempDir
    Path dir;

    @Test
    void resolvesNamesSlugsAndPermissionForms() throws Exception {
        Path f = dir.resolve("p.csv");
        Files.writeString(f, """
                role_name,module_slug,permission
                CSA,payments,7
                CSA,cards,view;initiate
                """);
        List<NewRoleModulePermission> p = RolePermissionFileReader.read(f, refs);

        assertEquals(2, p.size());
        assertEquals(CSA, p.get(0).getRoleId());
        assertEquals(PAYMENTS, p.get(0).getModuleId());
        assertEquals(7, p.get(0).getPermission());
        assertEquals(3, p.get(1).getPermission());   // view(1) + initiate(2)
    }

    @Test
    void acceptsIdsAndAllKeyword() throws Exception {
        Path f = dir.resolve("p.csv");
        Files.writeString(f, "role_id,module_id,permission\n" + ADMIN_A + "," + CARDS + ",all\n");
        assertEquals(7, RolePermissionFileReader.read(f, refs).get(0).getPermission());
    }

    @Test
    void reportsEveryProblem() throws Exception {
        Path f = dir.resolve("p.csv");
        Files.writeString(f, """
                role_name,module_slug,permission
                nope,payments,7
                admin,payments,7
                CSA,missing,7
                CSA,payments,9
                CSA,payments,fly
                CSA,payments,view
                CSA,payments,approve
                """);
        String msg = assertThrows(IllegalArgumentException.class, () -> RolePermissionFileReader.read(f, refs)).getMessage();
        assertTrue(msg.contains("row 2") && msg.contains("role_name 'nope' not found"), msg);
        assertTrue(msg.contains("row 3") && msg.contains("ambiguous"), msg);
        assertTrue(msg.contains("row 4") && msg.contains("module_slug 'missing' not found"), msg);
        assertTrue(msg.contains("row 5") && msg.contains("must be 1..7"), msg);
        assertTrue(msg.contains("row 6") && msg.contains("unknown permission 'fly'"), msg);
        assertTrue(msg.contains("row 8") && msg.contains("more than once"), msg);
    }
}
