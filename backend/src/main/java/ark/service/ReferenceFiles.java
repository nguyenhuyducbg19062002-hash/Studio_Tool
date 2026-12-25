package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import ark.config.Config;
import ark.entity.GeneratedFile;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.entity.ScriptReference.ImageStatus;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.ArkException;
import ark.integration.byteplus.ImageGenerator;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * File ảnh tham chiếu trên máy: chép vào thư mục người dùng, cất bản cũ, đặt tên không trùng, xoá file.
 * Tách từ ScriptImageRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ReferenceFiles {
    private final ScriptImageRunner sr;

    ReferenceFiles(ScriptImageRunner sr) {
        this.sr = sr;
    }

    /** Tên thư mục con theo loại mã (giống cấu trúc “Anh REF” người dùng hay dùng). */
    public static String kindFolder(ScriptReference.Kind k) {
        return switch (k) {
            case CHARACTER -> "NHAN VAT";
            case LOCATION -> "BOI CANH";
            case PROP -> "DAO CU";
            default -> "KHAC";
        };
    }
    /** Chép ảnh đã duyệt vào &lt;thư mục riêng&gt;/&lt;loại&gt;/&lt;MÃ&gt;.&lt;đuôi&gt; (tự tạo thư mục); file cũ trùng tên chuyển vào _cu/. */
    Path copyToUserFolder(ScriptProject project, ScriptReference r, Path source) throws IOException {
        Path base = Path.of(project.getRefSaveDir());
        // Dự án khác cũng lưu vào thư mục này → tách thư mục con theo tên dự án để ảnh trùng mã không đè lên nhau
        Path norm = base.toAbsolutePath().normalize();
        boolean shared = sr.projects.findAll().stream().anyMatch(o -> !o.getId().equals(project.getId()) && o.getRefSaveDir() != null
                && "FOLDER".equals(o.getRefSaveMode()) && Path.of(o.getRefSaveDir()).toAbsolutePath().normalize().equals(norm));
        if (shared) base = base.resolve(safeName(project.getName()));
        Path dir = base.resolve(kindFolder(r.getKind()));
        Files.createDirectories(dir);
        Path target = dir.resolve(source.getFileName().toString());
        if (Files.exists(target)) {
            Files.move(target, unique(dir.resolve(ScriptImageRunner.ARCHIVE_DIR), r.getCode() + "_" + java.time.LocalDateTime.now().format(ScriptImageRunner.STAMP), ext(target)));
        }
        Files.copy(source, target);
        return target;
    }
    static String safeName(String s) {
        String n = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return n.isEmpty() ? "du-an" : n.length() > 80 ? n.substring(0, 80) : n;
    }
    void archive(GeneratedFile f, Path dir, String code) throws IOException {
        Path p = sr.fileLibrary.pathOf(f);
        sr.fileLibrary.move(f, unique(dir.resolve(ScriptImageRunner.ARCHIVE_DIR), code + "_" + java.time.LocalDateTime.now().format(ScriptImageRunner.STAMP), ext(p)));
    }
    void deleteFileQuietly(Long fileId) {
        try {
            GeneratedFile f = sr.fileLibrary.existing(List.of(fileId)).stream().findFirst().orElse(null);
            if (f != null && sr.fileLibrary.outsideOutput(f)) {
                // Ảnh trong thư mục dự án của người dùng: không xoá, cất vào _bo/ bên cạnh
                Path p = sr.fileLibrary.pathOf(f);
                if (Files.isRegularFile(p)) {
                    String n = p.getFileName().toString();
                    String base = n.contains(".") ? n.substring(0, n.lastIndexOf('.')) : n;
                    Files.move(p, unique(p.getParent().resolve("_bo"), base, ext(p)));
                }
            }
            sr.fileLibrary.delete(fileId);

        } catch (Exception e) {
            log.warn("Cannot delete pending image {}: {}", fileId, e.getMessage());
        }
    }
    static String ext(Path p) {
        String n = p.getFileName().toString();
        int i = n.lastIndexOf('.');
        return i < 0 ? "jpeg" : n.substring(i + 1).toLowerCase(Locale.ROOT);
    }
    static Path unique(Path dir, String base, String ext) throws IOException {
        Files.createDirectories(dir);
        Path t = dir.resolve(base + "." + ext);
        for (int v = 2; Files.exists(t); v++) t = dir.resolve(base + "_" + v + "." + ext);
        return t;
    }
    static void deleteQuietly(Path dir) {
        try (var s = Files.walk(dir)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
        } catch (IOException ignored) {
            // thư mục tạm
        }
    }
    /** Đuôi theo nội dung file: png / jpg / webp (không rõ thì png). */
    static String imageExt(Path p) throws IOException {
        byte[] h = new byte[12];
        try (java.io.InputStream in = Files.newInputStream(p)) {
            int n = in.readNBytes(h, 0, 12);
            if (n >= 3 && (h[0] & 0xff) == 0xFF && (h[1] & 0xff) == 0xD8 && (h[2] & 0xff) == 0xFF) return "jpg";
            if (n >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F' && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return "webp";
        }
        return "png";
    }
}
