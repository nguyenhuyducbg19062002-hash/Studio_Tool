package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import ark.dto.ScriptProjectUpdateRequest;
import ark.entity.ScriptProject;
import ark.repository.ScriptProjectRepository;

/** 02/01/2027: cài đặt đọc từ thư mục dự án (.ark/project.json) qua cùng phép kiểm với cài đặt gửi từ giao diện. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:saved-settings;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class SavedProjectSettingsTest {
    @MockBean(answer = org.mockito.Answers.RETURNS_MOCKS) ScriptRunner runner;
    @MockBean ScriptImageRunner imageRunner;
    @Autowired ProjectFolderService folders;
    @Autowired ScriptService service;
    @Autowired ScriptProjectRepository projects;

    private static ScriptProjectUpdateRequest req() { return new ScriptProjectUpdateRequest(); }

    private Path folder(String settings) throws Exception {
        Path root = Files.createTempDirectory("ark-goc").resolve("du an");
        Files.createDirectories(root.resolve("Anh rieng"));
        Files.createDirectories(root.resolve(".ark"));
        Files.writeString(root.resolve(".ark/project.json"), "{\"settings\":{" + settings + "}}");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(root.resolve("video-prompts.xlsx"))) {
            Sheet s = wb.createSheet("seedance");
            String[][] rows = {{"STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance"},
                    {"1", "EP01-S1-A", "5", "@Image 1 = CHAR-A", "@Image 1 is A."}};
            for (int i = 0; i < rows.length; i++) {
                Row r = s.createRow(i);
                for (int j = 0; j < rows[i].length; j++) r.createCell(j).setCellValue(rows[i][j]);
            }
            wb.write(out);
        }
        return root;
    }

    @Test
    void settingsOutsideTheLimitsAreDroppedButTheRestIsKept() throws Exception {
        Path root = folder("\"ratio\":\"9:16\",\"maxParallel\":5000,\"imageParallel\":5000,\"maxAttempts\":100000,"
                + "\"refFolder\":\"..\",\"videoFolder\":\"../..\"");
        ScriptProject p = projects.findById(folders.open(root.toString(), null).project().id()).orElseThrow();
        assertEquals("9:16", p.getRatio(), "trường đúng vẫn được lấy lại");
        assertTrue(p.getMaxParallel() <= 999 && p.getImageParallel() <= 999 && p.getMaxAttempts() <= 10);
        assertNull(p.getRefFolder());
        assertNull(p.getVideoFolder());
        assertTrue(ProjectFolderService.refDirOf(p).startsWith(root));
    }

    @Test
    void validOldProjectKeepsItsSettings() throws Exception {
        Path root = folder("\"ratio\":\"9:16\",\"maxParallel\":12,\"imageParallel\":7,\"maxAttempts\":5,\"refFolder\":\"Anh rieng\","
                + "\"resolution\":\"480p\"");
        ScriptProject p = projects.findById(folders.open(root.toString(), null).project().id()).orElseThrow();
        assertEquals(12, p.getMaxParallel());
        assertEquals(7, p.getImageParallel());
        assertEquals(5, p.getMaxAttempts());
        assertEquals("Anh rieng", p.getRefFolder());
        assertEquals("480p", p.getResolution());
    }

    @Test
    void everyCallerOfUpdateIsChecked() throws Exception {
        Long id = folders.open(folder("").toString(), null).project().id();
        var many = req();
        many.setMaxParallel(5000);
        assertThrows(IllegalArgumentException.class, () -> service.update(id, many));
        for (String name : new String[] {"..", ".", " .. ", "a/../..", "C:\\Windows"}) {
            var r = req();
            r.setRefFolder(name);
            assertThrows(IllegalArgumentException.class, () -> service.update(id, r), name);
        }
    }

    /** Giá trị sai đã nằm sẵn trong cơ sở dữ liệu (mở thư mục bằng bản cũ). */
    @Test
    void badValuesAlreadyStoredAreNotUsed() throws Exception {
        Path root = folder("");
        ScriptProject p = projects.findById(folders.open(root.toString(), null).project().id()).orElseThrow();
        p.setRefFolder("..");
        p.setVideoFolder("..");
        p.setMaxParallel(5000);
        p.setMaxAttempts(100000);
        p = projects.save(p);
        assertTrue(ProjectFolderService.refDirOf(p).startsWith(root));
        assertTrue(ProjectFolderService.videoDirOf(p).startsWith(root));
        assertEquals(999, p.getMaxParallel());
        assertEquals(10, p.getMaxAttempts());
        var scan = folders.scan(root.toString(), null);
        assertTrue(scan.refDir() == null || !scan.refDir().toString().contains(".."));
    }
}
