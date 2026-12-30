package ark.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class MusicControllerTest {
    @TempDir Path dir;

    @Test
    void uploadReplacesSongAndServesIt() throws Exception {
        MusicController c = new MusicController(dir.resolve("music"));
        assertNull(c.info().get("name"));
        assertEquals(404, c.file().getStatusCode().value());

        c.upload(new MockMultipartFile("file", "Bai cu.mp3", "audio/mpeg", new byte[] {1, 2}));
        c.upload(new MockMultipartFile("file", "See You Again.m4a", "audio/mp4", new byte[] {3, 4, 5}));
        assertEquals("See You Again", c.info().get("name"));
        try (var s = Files.list(dir.resolve("music"))) {
            assertEquals(1, s.count()); // bài cũ đã bị thay
        }
        assertEquals("audio/mp4", c.file().getHeaders().getContentType().toString());

        assertThrows(IllegalArgumentException.class, () -> c.upload(new MockMultipartFile("file", "x.exe", null, new byte[] {1})));
        c.remove();
        assertNull(c.info().get("name"));
    }
}
