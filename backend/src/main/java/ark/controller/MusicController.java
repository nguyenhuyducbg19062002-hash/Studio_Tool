package ark.controller;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Nhạc nền của giao diện: một file nhạc nằm trên TỪNG MÁY ở {@code ~/.studio-tool/music/} (không đóng gói vào app –
 * repo công khai, nhạc có bản quyền). Chọn bài ở sidebar → tải lên thay bài cũ; giao diện phát lặp, bật / tắt tuỳ người.
 */
@RestController
@RequestMapping("/api/v1/music")
public class MusicController {
    static final Set<String> EXT = Set.of("mp3", "m4a", "aac", "ogg", "wav", "flac", "webm");

    private final Path dir;

    public MusicController() {
        this(Path.of(System.getProperty("user.home"), ".studio-tool", "music"));
    }

    MusicController(Path dir) {
        this.dir = dir;
    }

    static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    /** Bài đang dùng (file nhạc mới nhất trong thư mục), null nếu chưa có. */
    Path current() throws IOException {
        if (!Files.isDirectory(dir)) return null;
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).filter(p -> EXT.contains(ext(p.getFileName().toString())))
                    .max((a, b) -> {
                        try {
                            return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b));
                        } catch (IOException e) {
                            return 0;
                        }
                    }).orElse(null);
        }
    }

    @GetMapping
    public Map<String, Object> info() throws IOException {
        Path p = current();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p == null ? null : p.getFileName().toString().replaceFirst("\\.[^.]+$", ""));
        m.put("version", p == null ? 0 : Files.getLastModifiedTime(p).toMillis());
        return m;
    }

    @GetMapping("/file")
    public ResponseEntity<Resource> file() throws IOException {
        Path p = current();
        if (p == null) return ResponseEntity.notFound().build();
        String type = switch (ext(p.getFileName().toString())) {
            case "mp3" -> "audio/mpeg";
            case "m4a", "aac" -> "audio/mp4";
            case "ogg" -> "audio/ogg";
            case "wav" -> "audio/wav";
            case "flac" -> "audio/flac";
            default -> "audio/webm";
        };
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).body(new FileSystemResource(p));
    }

    /** Đổi bài: file mới thay toàn bộ bài cũ. */
    @PostMapping
    public Map<String, Object> upload(@RequestParam("file") MultipartFile f) throws IOException {
        String name = Path.of(f.getOriginalFilename() == null ? "nhac.mp3" : f.getOriginalFilename()).getFileName().toString();
        if (!EXT.contains(ext(name))) throw new IllegalArgumentException("Chỉ nhận file nhạc: " + String.join(", ", EXT));
        Files.createDirectories(dir);
        Path tmp = dir.resolve(".upload.part");
        try (InputStream in = f.getInputStream()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }
        clear();
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        return info();
    }

    @DeleteMapping
    public Map<String, Object> remove() throws IOException {
        clear();
        return info();
    }

    private void clear() throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.filter(x -> EXT.contains(ext(x.getFileName().toString()))).toList()) Files.deleteIfExists(p);
        }
    }
}
