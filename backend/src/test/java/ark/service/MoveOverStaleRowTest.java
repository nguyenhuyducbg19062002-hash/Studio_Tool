package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import ark.config.Config;
import ark.entity.GeneratedFile;
import ark.entity.MediaKind;
import ark.repository.GeneratedFileRepository;

/**
 * Thư mục dự án bị đổi tên / thay bằng bộ giao mới: bản ghi thư viện cũ vẫn giữ đường dẫn Ảnh tham chiếu/MÃ.jpg (file
 * không còn). Duyệt ảnh mới chuyển vào đúng đường dẫn đó → trước đây trùng khoá đường dẫn, không duyệt được
 * (IDEA _05_12_01, 06/12/2026).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:move-stale;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class MoveOverStaleRowTest {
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

    @MockBean ScriptRunner videoRunner;

    @Autowired FileLibraryService library;
    @Autowired GeneratedFileRepository repo;

    @Test
    void moveOntoPathHeldByStaleRowReplacesIt() throws Exception {
        Path dir = library.root().resolve("assets").resolve("du-an-test");
        Files.createDirectories(dir);
        Path target = dir.resolve("Ảnh tham chiếu").resolve("CHAR-A-1.jpg");
        GeneratedFile stale = new GeneratedFile();
        stale.setPath(library.relative(target));
        stale.setKind(MediaKind.IMAGE);
        stale = repo.save(stale); // file không còn trên đĩa

        Path pending = dir.resolve("pending.jpg");
        Files.write(pending, new byte[] {1, 2, 3});
        GeneratedFile f = new GeneratedFile();
        f.setPath(library.relative(pending));
        f.setKind(MediaKind.IMAGE);
        f = repo.save(f);

        GeneratedFile moved = library.move(f, target);
        assertTrue(Files.isRegularFile(target));
        assertEquals(f.getId(), library.findByPath(target).orElseThrow().getId());
        assertTrue(repo.findById(stale.getId()).isEmpty());
        assertEquals(f.getId(), moved.getId());
    }
}
