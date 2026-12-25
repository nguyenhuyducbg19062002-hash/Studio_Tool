package ark.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ark.config.Config;
import ark.dto.GeneratedFileDto;
import ark.dto.PageResponse;
import ark.dto.ScriptClipDto;
import ark.dto.ScriptClipUpdateRequest;
import ark.dto.ScriptProjectDto;
import ark.dto.ScriptProjectUpdateRequest;
import ark.dto.ScriptRedoRequest;
import ark.dto.ScriptReferenceDto;
import ark.entity.GeneratedFile;
import ark.entity.MediaKind;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.repository.GeneratedFileRepository;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import lombok.RequiredArgsConstructor;

/**
 * Chọn clip theo mã / STT / khoảng, tên cảnh, số trong mã, so tên file với mã ảnh tham chiếu.
 * Tách từ ScriptService.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class ScriptCodes {
    private final ScriptService sr;

    ScriptCodes(ScriptService sr) {
        this.sr = sr;
    }

    /**
     * Ô tìm là danh sách chọn clip khi mọi mục (ngăn bằng dấu phẩy / chấm phẩy / khoảng trắng) đều là STT ("12", "#12"),
     * khoảng STT ("10-15") hoặc đúng mã một clip ("EP01-S1-A") → lọc đúng các clip đó. Không thì null (tìm chữ như cũ).
     */
    static java.util.function.Predicate<ScriptClip> pickList(String query, List<ScriptClip> all) {
        if (query == null || query.isBlank()) return null;
        String norm = query.trim().replaceAll("\\s*[-–]\\s*", "-").replaceAll("#\\s+", "#");
        List<int[]> ranges = new ArrayList<>();
        Set<String> codes = new java.util.HashSet<>();
        Set<String> known = new java.util.HashSet<>();
        for (ScriptClip c : all) known.add(c.getCode().toLowerCase(Locale.ROOT));
        for (String tok : norm.split("[,;\\s]+")) {
            String t = tok.trim().toLowerCase(Locale.ROOT);
            if (t.isEmpty()) continue;
            Matcher m = ScriptService.STT_QUERY.matcher(t);
            if (m.matches()) {
                int a = Integer.parseInt(m.group(1)), b = m.group(2) == null ? a : Integer.parseInt(m.group(2));
                ranges.add(new int[] {Math.min(a, b), Math.max(a, b)});
            } else if (known.contains(t)) {
                codes.add(t);
            } else {
                return null; // có mục không phải STT / mã → tìm chữ
            }
        }
        if (ranges.isEmpty() && codes.isEmpty()) return null;
        return c -> codes.contains(c.getCode().toLowerCase(Locale.ROOT))
                || ranges.stream().anyMatch(r -> c.getSeq() >= r[0] && c.getSeq() <= r[1]);
    }
    static String sceneOf(ScriptClip c) {
        return c.getSceneTitle() == null || c.getSceneTitle().isBlank() ? "(Không có tên cảnh)" : c.getSceneTitle().trim();
    }
    static Integer numberOf(String code) {
        Matcher m = Pattern.compile("^(\\d+)").matcher(code);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }
    /** Chỉ mã thuần số (019 khớp "19", nhưng 019A thì không). */
    static Integer numberOfExact(String code) {
        return code.matches("\\d+") ? Integer.valueOf(code) : null;
    }
    static boolean nameMatchesCode(String name, String code) {
        return AssetLibraryService.nameMatchesCode(name, code);
    }
}
