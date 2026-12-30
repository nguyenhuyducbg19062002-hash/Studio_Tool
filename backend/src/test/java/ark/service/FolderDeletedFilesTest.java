package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
 * Xoá video / ảnh trong thư mục dự án rồi Quét lại → app không hiện lại file đã xoá: cảnh Xong (kể cả còn mã task Veo)
 * về chờ tạo lại, mã ảnh về thiếu ảnh; xoá bản _v2 mà còn bản cũ thì dùng bản cũ.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:folder-deleted;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class FolderDeletedFilesTest {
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
    @Autowired ScriptReferenceRepository refs;
    @Autowired ark.repository.ScriptProjectRepository projects;
    @Autowired ark.repository.ClipUpscaleRepository ups;

    @Test
    void deletedVideosAndImagesAreDroppedOnRescan() throws Exception {
        Path root = Files.createTempDirectory("Xoa file ");
        Path refDir = Files.createDirectories(root.resolve("Ảnh tham chiếu"));
        for (String code : List.of("CHAR-A", "LOC-1")) {
            ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "png", refDir.resolve(code + ".png").toFile());
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(root.resolve("prompts.xlsx"))) {
            Sheet s = wb.createSheet("seedance");
            row(s, 0, "STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance");
            row(s, 1, "1", "001", "15", "@Image 1 = CHAR-A / @Image 2 = LOC-1", "@Image 1 walks in @Image 2.");
            row(s, 2, "2", "002", "15", "@Image 1 = CHAR-A", "@Image 1 sits.");
            row(s, 3, "3", "003", "15", "@Image 1 = CHAR-A", "@Image 1 stands.");
            wb.write(out);
        }
        Long id = folders.open(root.toString(), null).project().id();
        Path videos = ProjectFolderService.videoDirOf(projects.findById(id).orElseThrow());
        Files.createDirectories(videos);
        Files.write(videos.resolve("001.mp4"), new byte[] {1});
        Files.write(videos.resolve("002.mp4"), new byte[] {1});
        Files.write(videos.resolve("003.mp4"), new byte[] {1});
        Files.write(videos.resolve("003_v2.mp4"), new byte[] {2});
        Files.setLastModifiedTime(videos.resolve("003_v2.mp4"), java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 60_000));
        assertEquals(3, folders.rescan(id).synced().scenesDone());

        // cảnh 001 tạo qua Veo: còn giữ mã task sau khi Xong
        ScriptClip c1 = clips.findByProjectIdOrderBySeq(id).get(0);
        c1.setTaskId("veo:2:abc");
        clips.save(c1);
        Long v2 = clips.findByProjectIdOrderBySeq(id).get(2).getFileId();

        Files.delete(videos.resolve("001.mp4"));
        Files.delete(videos.resolve("003_v2.mp4"));
        Files.delete(refDir.resolve("LOC-1.png"));
        ProjectFolderService.SyncResult sy = folders.rescan(id).synced();
        assertEquals(1, sy.scenesReopened());
        assertEquals(1, sy.refsCleared());

        List<ScriptClip> cs = clips.findByProjectIdOrderBySeq(id);
        assertEquals(ScriptClip.Status.PENDING, cs.get(0).getStatus());
        assertNull(cs.get(0).getFileId());
        assertNull(cs.get(0).getTaskId());
        assertEquals(ScriptClip.Status.SUCCEEDED, cs.get(1).getStatus());
        assertEquals(ScriptClip.Status.SUCCEEDED, cs.get(2).getStatus());
        assertNotNull(cs.get(2).getFileId());
        org.junit.jupiter.api.Assertions.assertNotEquals(v2, cs.get(2).getFileId()); // về bản 003.mp4 còn lại

        for (ScriptReference r : refs.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (r.getCode().equals("LOC-1")) assertNull(r.getFileId());
            else assertNotNull(r.getFileId(), r.getCode());
        }
        // quét lại lần nữa: không đổi gì
        sy = folders.rescan(id).synced();
        assertEquals(0, sy.scenesReopened());
        assertEquals(0, sy.refsCleared());
    }

    @Test
    void deleted4kFileIsRequeuedOnRescan() throws Exception {
        Path root = Files.createTempDirectory("Xoa 4K ");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(root.resolve("prompts.xlsx"))) {
            Sheet s = wb.createSheet("seedance");
            row(s, 0, "STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance");
            row(s, 1, "1", "001", "15", "", "Walk.");
            row(s, 2, "2", "002", "15", "", "Sit.");
            wb.write(out);
        }
        Long id = folders.open(root.toString(), null).project().id();
        Path videos = Files.createDirectories(ProjectFolderService.videoDirOf(projects.findById(id).orElseThrow()));
        Files.write(videos.resolve("001.mp4"), new byte[] {1});
        Files.write(videos.resolve("002.mp4"), new byte[] {1});
        assertEquals(2, folders.rescan(id).synced().scenesDone());
        Path dir4k = Files.createDirectories(videos.resolve("4K"));
        List<ScriptClip> cs = clips.findByProjectIdOrderBySeq(id);
        for (ScriptClip c : cs) {
            ark.entity.ClipUpscale u = new ark.entity.ClipUpscale(c.getId(), id);
            u.setStatus(ark.entity.ClipUpscale.Status.DONE);
            u.setSourceFileId(c.getFileId());
            u.setOutPath(Files.write(dir4k.resolve(c.getSeq() + ".mp4"), new byte[] {4}).toString());
            ups.save(u);
        }
        Files.delete(Path.of(ups.findById(cs.get(1).getId()).orElseThrow().getOutPath()));

        assertEquals(1, folders.rescan(id).synced().upscaleLost());
        assertEquals(ark.entity.ClipUpscale.Status.DONE, ups.findById(cs.get(0).getId()).orElseThrow().getStatus());
        org.junit.jupiter.api.Assertions.assertNotEquals(ark.entity.ClipUpscale.Status.DONE,
                ups.findById(cs.get(1).getId()).map(ark.entity.ClipUpscale::getStatus).orElse(null));
        assertEquals(0, folders.rescan(id).synced().upscaleLost());
    }

    private static void row(Sheet s, int i, String... v) {
        Row r = s.createRow(i);
        for (int c = 0; c < v.length; c++) r.createCell(c).setCellValue(v[c]);
    }
}
