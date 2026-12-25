package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import ark.config.Config;
import ark.entity.ScriptClip;
import ark.entity.ScriptReference;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptReferenceRepository;

/**
 * Bộ đầu vào hero-name: sheet "seedance" (STT | Segment ID | Thời lượng | ID reference | Prompt Seedance),
 * ảnh trong "Tham chiếu/" đặt tên theo mã (kể cả CHAR-X@look), và Tham chiếu/references.json.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hero-name;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class HeroNameFolderImportTest {
    @TestConfiguration
    static class FakeConfig {
        @Bean
        @Primary
        Config testConfig() throws java.io.IOException {
            Config c = mock(Config.class);
            when(c.apiKey()).thenReturn("test-key");
            when(c.baseUrl()).thenReturn("http://127.0.0.1:9");
            when(c.outputDir()).thenReturn(Files.createTempDirectory("ark-test-out"));
            when(c.accessKey()).thenReturn("");
            when(c.secretKey()).thenReturn("");
            when(c.assetGroup()).thenReturn("");
            when(c.projectName()).thenReturn("");
            return c;
        }
    }

    @MockBean(answer = org.mockito.Answers.RETURNS_MOCKS) ScriptRunner runner;
    @MockBean ScriptImageRunner imageRunner;

    @Autowired ProjectFolderService folders;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptService service;
    @Autowired ScriptReferenceRepository refs;

    static final String JSON = """
            {"schema": "references/2",
             "characters": [
               {"id": "CHAR-SAMUEL", "name": "Samuel", "subject": "one adult man, age 36",
                "design": {"face": "Long lean face.", "wardrobe": "A long dust-gray coat."},
                "looks": [{"key": "base"}, {"key": "hat", "phrase": "a battered hat", "look_note": "plus a battered brown hat"}]},
               {"id": "CHAR-GRACE", "name": "Grace", "subject": "one young woman"}],
             "locations": [
               {"id": "LOC-SQUARE", "name": "Courthouse square", "place": "A dusty square.", "light": "Hard sun.",
                "states": [{"key": "base"}, {"key": "statue", "delta": "the statue stands on the pedestal"}]}],
             "props": [{"id": "PROP-BLUE-SCARF", "subject": "A blue cotton scarf.", "colours": "faded blue"}]}
            """;

    @Test
    void opensHeroNameFolder() throws Exception {
        Path root = Files.createTempDirectory("Idea 25 ");
        Path refDir = Files.createDirectories(root.resolve("Tham chiếu"));
        for (String code : List.of("CHAR-SAMUEL", "CHAR-SAMUEL@hat", "CHAR-GRACE", "LOC-SQUARE@statue", "PROP-BLUE-SCARF")) {
            ImageIO.write(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB), "png", refDir.resolve(code + ".png").toFile());
        }
        Files.writeString(refDir.resolve("references.json"), JSON, StandardCharsets.UTF_8);
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(root.resolve("hero-name-video-prompts.xlsx"))) {
            Sheet s = wb.createSheet("seedance");
            row(s, 0, "STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance");
            row(s, 1, "1", "EP01-S1-A", "24",
                    "@Image 1 = CHAR-SAMUEL@hat\n@Image 2 = CHAR-GRACE\n@Image 3 = LOC-SQUARE@statue",
                    "@Image 1 is Samuel. @Image 2 is Grace. @Image 3 is the square.");
            row(s, 2, "2", "EP01-S1-B", "30", "@Image 1 = CHAR-SAMUEL / @Image 2 = PROP-BLUE-SCARF",
                    "@Image 1 is Samuel holding @Image 2.");
            Sheet n = wb.createSheet("Ghi chú");
            row(n, 0, "Mục", "Nội dung");
            row(n, 1, "Thời lượng", "Cột C = duration_s");
            wb.write(out);
        }

        ProjectFolderService.OpenResult r = folders.open(root.toString(), null);
        Long id = r.project().id();

        List<ScriptClip> cs = clips.findByProjectIdOrderBySeq(id);
        assertEquals(List.of("EP01-S1-A", "EP01-S1-B"), cs.stream().map(ScriptClip::getCode).toList());
        assertEquals("CHAR-SAMUEL@hat,CHAR-GRACE,LOC-SQUARE@statue", cs.get(0).getRefCodes());
        assertEquals("CHAR-SAMUEL,PROP-BLUE-SCARF", cs.get(1).getRefCodes());
        assertEquals(24, cs.get(0).getDuration());
        assertEquals(30, cs.get(1).getDuration());
        assertTrue(cs.get(0).getPrompt().startsWith("@Image 1 is Samuel."));
        assertEquals("Tập 1 · Cảnh 1", cs.get(0).getSceneTitle());
        assertEquals(List.of(1, 2), cs.stream().map(ScriptClip::getSeq).toList());
        assertEquals(List.of("EP01-S1-B"), service.clips(id, null, "2", 1, 20).items().stream().map(x -> x.code()).toList());
        assertEquals(2, service.clips(id, null, "#1-2", 1, 20).items().size());
        assertEquals(2, service.clips(id, null, "1,2,99", 1, 20).items().size());
        assertEquals(List.of("EP01-S1-B"), service.clips(id, null, "2, 50 - 60", 1, 20).items().stream().map(x -> x.code()).toList());
        assertEquals(2, service.clips(id, null, "1; EP01-S1-B", 1, 20).items().size());
        assertEquals(1, service.clips(id, null, "Samuel holding", 1, 20).items().size()); // chữ thường vẫn tìm trong prompt
        assertEquals(List.of("EP01-S1-A"), service.clips(id, null, "ep01-s1-a", 1, 20).items().stream().map(x -> x.code()).toList());

        Map<String, ScriptReference> byCode = refs.findByProjectIdOrderByKindAscCodeAsc(id).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, x -> x));
        assertEquals(5, byCode.size());
        byCode.values().forEach(x -> assertNotNull(x.getFileId(), x.getCode() + " chưa được gán ảnh"));
        assertEquals("Samuel (hat)", byCode.get("CHAR-SAMUEL@hat").getName());
        assertEquals("CHAR-SAMUEL", byCode.get("CHAR-SAMUEL@hat").getIdentityCode());
        assertNull(byCode.get("CHAR-SAMUEL").getIdentityCode());
        assertTrue(byCode.get("CHAR-SAMUEL@hat").getDescription().contains("battered brown hat"));
        assertEquals("Courthouse square (statue)", byCode.get("LOC-SQUARE@statue").getName());
        assertTrue(byCode.get("LOC-SQUARE@statue").getDescription().contains("statue stands"));
        assertEquals("Blue scarf", byCode.get("PROP-BLUE-SCARF").getName());
        assertTrue(byCode.get("PROP-BLUE-SCARF").getImagePrompt().contains("blue cotton scarf"));
    }

    /** IDEA 40 (10/12/2026): cột mã tên "Clip ID" thay cho "Segment ID" – trước đây app báo "Không thấy file Excel danh sách cảnh". */
    @Test
    void opensClipIdHeader() throws Exception {
        Path root = Files.createTempDirectory("Idea 40 ");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(root.resolve("all-video-prompts.xlsx"))) {
            Sheet s = wb.createSheet("seedance");
            row(s, 0, "STT", "Clip ID", "Thời lượng", "ID reference", "Prompt Seedance");
            row(s, 1, "1", "EP01-S1-A", "21", "@Image 1 = CHAR-MARCUS\n@Image 2 = PROP-MUSTANG@hood-open",
                    "1. @Image 1 is Marcus Reed beside @Image 2.");
            row(s, 2, "2", "EP01-S1-B", "19", "@Image 1 = CHAR-MARCUS@tech", "2. @Image 1 is Marcus Reed.");
            // clip ghép 2 đoạn của 2 cảnh liền nhau: mã có dấu + (trước đây bị bỏ → ảnh chỉ clip này dùng không được tạo)
            row(s, 3, "3", "EP07-S1-B+EP07-S2-A", "24", "@Image 1 = CHAR-CLERK\n@Image 2 = PROP-FOLDER", "3. @Image 1 is the clerk.");
            wb.write(out);
        }
        ProjectFolderService.OpenResult r = folders.open(root.toString(), null);
        List<ScriptClip> cs = clips.findByProjectIdOrderBySeq(r.project().id());
        assertEquals(List.of("EP01-S1-A", "EP01-S1-B", "EP07-S1-B+EP07-S2-A"), cs.stream().map(ScriptClip::getCode).toList());
        assertEquals("CHAR-CLERK,PROP-FOLDER", cs.get(2).getRefCodes());
        assertEquals("Tập 7 · Cảnh 1", cs.get(2).getSceneTitle());
        assertEquals("CHAR-MARCUS,PROP-MUSTANG@hood-open", cs.get(0).getRefCodes());
        assertEquals(21, cs.get(0).getDuration());
        assertEquals("Tập 1 · Cảnh 1", cs.get(0).getSceneTitle());
        assertTrue(cs.get(0).getPrompt().startsWith("@Image 1 is Marcus Reed"));
    }

    @Test
    void sceneFromSegmentId() {
        assertEquals("Tập 1 · Cảnh 1", ScriptImportService.sceneOf("EP01-S1-A"));
        assertEquals("Tập 11 · Cảnh 2", ScriptImportService.sceneOf("EP11-S2-A"));
        assertEquals("Tập 3 · Cảnh 4", ScriptImportService.sceneOf("ep03-s4"));
        assertNull(ScriptImportService.sceneOf("001"));
    }

    private static void row(Sheet s, int i, String... v) {
        Row r = s.createRow(i);
        for (int c = 0; c < v.length; c++) r.createCell(c).setCellValue(v[c]);
    }

    @Autowired ScriptImportService importer;

    private static byte[] segments(String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("seedance");
            row(s, 0, "STT", "Clip ID", "Thời lượng", "ID reference", "Prompt Seedance");
            for (int i = 0; i < rows.length; i++) row(s, i + 1, rows[i]);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private ScriptClip clip(Long projectId, String code) {
        return clips.findByProjectIdAndCode(projectId, code).orElseThrow();
    }

    /**
     * 25/12/2026: prompt sửa bằng AI bên ngoài + ảnh gắn tay giữ nguyên khi nhập lại Excel; clip đã xong không bị tạo lại;
     * clip không còn trong Excel thì không chạy nữa, có lại thì chạy được.
     */
    @Test
    void reimportKeepsHandEditsAndMarksRemoved() throws Exception {
        String[][] v1 = {
                {"1", "EP01-S1-A", "10", "@Image 1 = CHAR-MIA", "1. A gốc."},
                {"2", "EP01-S1-B", "10", "@Image 1 = CHAR-MIA", "2. B gốc."},
                {"3", "EP01-S1-C", "10", "@Image 1 = CHAR-MIA", "3. C gốc."}};
        var r = importer.importFiles(List.of(new ScriptImportService.Source(new java.io.ByteArrayInputStream(segments(v1)), "all-video-prompts.xlsx")), null, "Reimport");
        Long pid = r.project().id();

        ScriptClip a = clip(pid, "EP01-S1-A");
        a.setStatus(ScriptClip.Status.SUCCEEDED);
        clips.save(a);
        ark.dto.ScriptClipUpdateRequest edit = new ark.dto.ScriptClipUpdateRequest();
        edit.setPrompt("B sửa bằng AI bên ngoài, có @Image 2 là LOC-SHOP.");
        edit.setRefCodes(List.of("CHAR-MIA", "LOC-SHOP"));
        service.updateClip(clip(pid, "EP01-S1-B").getId(), edit);

        String[][] v2 = {
                {"1", "EP01-S1-A", "10", "@Image 1 = CHAR-MIA", "1. A gốc."},
                {"2", "EP01-S1-B", "10", "@Image 1 = CHAR-MIA", "2. B bản Excel mới."}};
        var r2 = importer.importFiles(List.of(new ScriptImportService.Source(new java.io.ByteArrayInputStream(segments(v2)), "all-video-prompts.xlsx")), pid, null);

        ScriptClip b = clip(pid, "EP01-S1-B");
        assertEquals("B sửa bằng AI bên ngoài, có @Image 2 là LOC-SHOP.", b.getPrompt());
        assertEquals("CHAR-MIA,LOC-SHOP", b.getRefCodes());
        assertTrue(b.getExcelPrompt().contains("B bản Excel mới"));
        assertEquals(ScriptClip.Status.SUCCEEDED, clip(pid, "EP01-S1-A").getStatus());
        ScriptClip c = clip(pid, "EP01-S1-C");
        assertTrue(c.isRemovedFromSource());
        assertEquals(ScriptClip.Status.CANCELLED, c.getStatus());
        assertTrue(r2.warnings().stream().anyMatch(w -> w.contains("không còn trong Excel")), r2.warnings().toString());

        importer.importFiles(List.of(new ScriptImportService.Source(new java.io.ByteArrayInputStream(segments(v1)), "all-video-prompts.xlsx")), pid, null);
        c = clip(pid, "EP01-S1-C");
        assertEquals(ScriptClip.Status.PENDING, c.getStatus());
        assertTrue(!c.isRemovedFromSource());
        assertEquals("B sửa bằng AI bên ngoài, có @Image 2 là LOC-SHOP.", clip(pid, "EP01-S1-B").getPrompt());
    }
}
