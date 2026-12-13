package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewAppRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleFileReaderTest {

    @TempDir
    Path dir;

    @Test
    void readsDefaultRolesWithDefaults() throws Exception {
        Path f = dir.resolve("roles.csv");
        Files.writeString(f, "name,type\nCSA,SYSTEM\nAdmin,SYSTEM\n");
        List<NewAppRole> roles = RoleFileReader.read(f);

        assertEquals(2, roles.size());
        NewAppRole csa = roles.get(0);
        assertTrue(csa.isTemplate());                 // no cif => bank catalogue
        assertEquals("ACTIVE", csa.getStatus());      // default
        assertTrue(csa.getIsActive());
        assertEquals(csa.getId(), RoleFileReader.read(f).get(0).getId());   // derived id is stable
    }

    @Test
    void rejectsMissingTypeDuplicatesAndUnknownColumns() throws Exception {
        Path f = dir.resolve("roles.csv");
        Files.writeString(f, "name,type,cif,bogus\nA,SYSTEM,,x\nA,SYSTEM,,x\nB,,,x\n");
        String msg = assertThrows(IllegalArgumentException.class, () -> RoleFileReader.read(f)).getMessage();
        assertTrue(msg.contains("Unknown column 'bogus'"), msg);
        assertTrue(msg.contains("row 3") && msg.contains("duplicate role 'A'"), msg);
        assertTrue(msg.contains("row 4") && msg.contains("type is required"), msg);
    }
}
