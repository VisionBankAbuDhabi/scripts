package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewModule;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleFileReaderTest {

    @TempDir
    Path dir;

    @Test
    void readsCsvWithSnakeCaseHeadersAndDefaults() throws Exception {
        Path f = dir.resolve("m.csv");
        Files.writeString(f, """
                id,name,module_slug,module_type,is_limit_enabled,access_type,account_types
                ,Payments,payments,transfer,true,account,"[""savings"",""current""]"
                ,Admin,admin,,,administration,
                """);
        List<NewModule> m = ModuleFileReader.read(f);

        assertEquals(2, m.size());
        NewModule payments = m.get(0);
        assertEquals("Payments", payments.getName());
        assertEquals("transfer", payments.getModuleType());
        assertTrue(payments.getIsLimitEnabled());
        assertFalse(payments.getIsAuthorityMatrixEnabled());
        assertEquals(Set.of("savings", "current"), payments.getAccountTypes());
        NewModule admin = m.get(1);
        assertEquals("other", admin.getModuleType());      // default
        assertEquals("administration", admin.getAccessType());
        assertTrue(admin.getIsActive());                    // default
        // ids derived from slug => stable across runs
        assertEquals(ModuleFileReader.read(f).get(0).getId(), payments.getId());
    }

    @Test
    void acceptsCamelCaseHeaders() throws Exception {
        Path f = dir.resolve("m.csv");
        Files.writeString(f, "name,moduleSlug,isLimitEnabled\nPayments,payments,yes\n");
        assertTrue(ModuleFileReader.read(f).get(0).getIsLimitEnabled());
    }

    @Test
    void readsXlsx() throws Exception {
        Path f = dir.resolve("m.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(f)) {
            Sheet s = wb.createSheet();
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("name");
            h.createCell(1).setCellValue("module_slug");
            h.createCell(2).setCellValue("is_limit_enabled");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("Payments");
            r.createCell(1).setCellValue("payments");
            r.createCell(2).setCellValue(true);
            wb.write(out);
        }
        NewModule m = ModuleFileReader.read(f).get(0);
        assertEquals("payments", m.getModuleSlug());
        assertTrue(m.getIsLimitEnabled());
    }

    @Test
    void rejectsBadFileWithAllErrors() throws Exception {
        Path f = dir.resolve("m.csv");
        Files.writeString(f, """
                name,module_slug,is_limit_enabled,bogus
                A,dup,maybe,x
                B,dup,true,x
                ,c,true,x
                """);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ModuleFileReader.read(f));
        String msg = e.getMessage();
        assertTrue(msg.contains("Unknown column 'bogus'"), msg);
        assertTrue(msg.contains("row 2") && msg.contains("not a boolean"), msg);
        assertTrue(msg.contains("row 3") && msg.contains("duplicate module_slug"), msg);
        assertTrue(msg.contains("row 4") && msg.contains("name is required"), msg);
    }
}
