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
 * Phần phụ khi đổi clip sang dữ liệu cho giao diện: nguồn đã gửi, phân tích kiểm duyệt, file video.
 * Tách từ ScriptService.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class ScriptDtoParts {
    private final ScriptService sr;

    ScriptDtoParts(ScriptService sr) {
        this.sr = sr;
    }

    /** Nguồn + model đã gửi clip lần gần nhất; clip làm trước khi có ghi nhận này thì suy từ model của file video. */
    String sentVia(ScriptClip c) {
        return sentVia(c, null);
    }

    String sentVia(ScriptClip c, Map<Long, ark.entity.GeneratedFile> pageFiles) {
        if (c.getSentVia() != null) return c.getSentVia();
        if (c.getFileId() == null) return null;
        String m = file(c.getFileId(), pageFiles).map(ark.entity.GeneratedFile::getModel).orElse(null);
        return sentViaOfFileModel(m);
    }

    private java.util.Optional<ark.entity.GeneratedFile> file(Long id, Map<Long, ark.entity.GeneratedFile> pageFiles) {
        if (pageFiles != null) return java.util.Optional.ofNullable(pageFiles.get(id));
        return sr.files.findById(id);
    }
    /** "888-seedance2.0-933" → "888API · seedance2.0-933"; "veo-…" → "Veo · …"; còn lại (BytePlus) giữ nguyên model. */
    static String sentViaOfFileModel(String m) {
        if (m == null || m.isBlank()) return null;
        if (m.startsWith("888-")) return "888API · " + m.substring(4);
        if (m.startsWith("veo-")) return "Veo · " + m.substring(4);
        if (m.startsWith("botsd-")) return "BOTSD · " + m.substring(6);
        if (m.startsWith("boyesir-")) return "boyesir · " + m.substring(8);
        if (m.startsWith("1r-")) return "1Route · " + m.substring(3);
        return "BytePlus · " + m;
    }
    static Object parseAnalysis(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return ark.integration.byteplus.Json.parse(json);
        } catch (IllegalArgumentException e) {
            return Map.of("summary", json);
        }
    }
    GeneratedFileDto fileDto(Long fileId) {
        return fileDto(fileId, null);
    }

    GeneratedFileDto fileDto(Long fileId, Map<Long, ark.entity.GeneratedFile> pageFiles) {
        if (fileId == null) return null;
        return file(fileId, pageFiles).map(sr.fileLibrary::toDto).orElse(null);
    }

    /** Lời dễ hiểu cho lỗi của clip; null = câu gốc đã rõ. */
    static ark.integration.flow.FlowErrors.Friendly friendly(ark.entity.ScriptClip c) {
        String err = c.getError();
        if (c.maybeSent()) return new ark.integration.flow.FlowErrors.Friendly("Chưa chắc đã gửi", err, "MAYBE_SENT");
        ark.integration.flow.FlowErrors.Friendly f = ark.integration.flow.FlowErrors.friendly(err);
        // mã của Google thì giữ lời giải thích riêng, trừ lỗi đường truyền: lời chung nói được clip đã gửi chưa
        if (f != null && !(c.getTaskId() != null && java.util.Set.of("Lỗi mạng", "DOWNLOAD_FAILED", "JOB_MISSING").contains(f.code()))) return f;
        boolean waiting = c.getStatus() == ark.entity.ScriptClip.Status.PENDING;
        ark.exception.PlainError.Text t = ark.exception.PlainError.of(err, c.getTaskId() == null ? ark.exception.PlainError.Sent.NO : ark.exception.PlainError.Sent.YES,
                "clip", waiting);
        return t != null ? new ark.integration.flow.FlowErrors.Friendly(t.title(), t.hint(), f == null ? "LOI" : f.code()) : f;
    }

    static String imageError(ark.entity.ScriptReference r) {
        if (r.getImageError() == null || r.maybeSent()) return r.getImageError();
        ark.exception.PlainError.Text t = ark.exception.PlainError.of(r.getImageError(), r.getRemoteJob() == null ? ark.exception.PlainError.Sent.NO
                : ark.exception.PlainError.Sent.YES, "ảnh", r.getImageStatus() == ark.entity.ScriptReference.ImageStatus.PENDING);
        return t == null ? r.getImageError() : t.line();
    }
}
