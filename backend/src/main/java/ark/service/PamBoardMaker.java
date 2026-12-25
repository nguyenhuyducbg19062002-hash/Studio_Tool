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
 * Bảng bối cảnh PAM Seedance: ghép góc chính + góc phụ bằng máy, chờ ảnh đầu vào.
 * Tách từ ScriptImageRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class PamBoardMaker {
    private final ScriptImageRunner sr;

    PamBoardMaker(ScriptImageRunner sr) {
        this.sr = sr;
    }

    /** LOC-X là bảng bối cảnh khi dự án có cả LOC-X.primary và LOC-X.secondary. */
    static boolean isBoard(ScriptReference r, Set<String> codes) {
        return r.getKind() == ScriptReference.Kind.LOCATION && r.inputList().isEmpty() && r.getCode() != null && !r.getCode().contains(".")
                && codes.contains(r.getCode() + ".primary") && codes.contains(r.getCode() + ".secondary");
    }
    /** Ảnh đầu vào của mã: cột "ID reference", hoặc hai góc của bảng bối cảnh. */
    static List<String> inputsOf(ScriptReference r, Set<String> codes) {
        if (!r.inputList().isEmpty()) return r.inputList();
        return isBoard(r, codes) ? List.of(r.getCode() + ".primary", r.getCode() + ".secondary") : List.of();
    }
    /** Vừa duyệt góc chính / góc phụ → xếp bảng LOC-X vào hàng ghép (tự chờ góc còn lại). */
    void queueBoard(ScriptReference view) {
        String c = view.getCode();
        if (c == null || !(c.endsWith(".primary") || c.endsWith(".secondary"))) return;
        String board = c.substring(0, c.lastIndexOf('.'));
        sr.references.findByProjectIdAndCode(view.getProjectId(), board).ifPresent(b -> {
            if (b.getKind() != ScriptReference.Kind.LOCATION || b.isAwaitingImage()) return;
            sr.update(b.getId(), x -> {
                x.setImagePrompt(ScriptImageRunner.BOARD_PROMPT);
                x.setImageStatus(ImageStatus.PENDING);
                x.setImageError(null);
            });
        });
    }
    /** Ghép bảng bằng máy (không AI) rồi duyệt luôn: ảnh nằm ở Ảnh tham chiếu/LOC-X.png, PAM đọc được ngay. */
    void makeBoard(ScriptReference r, ScriptProject project, Consumer<String> say) throws Exception {
        say.accept("Ghép bảng bối cảnh từ " + r.getCode() + ".primary + .secondary");
        Path prim = sr.identityFile(r.getProjectId(), r.getCode() + ".primary");
        Path sec = sr.identityFile(r.getProjectId(), r.getCode() + ".secondary");
        if (prim == null || sec == null) throw new IllegalStateException("Ảnh góc chính / góc phụ của " + r.getCode() + " không còn file trên máy");
        Path target = ReferenceFiles.unique(sr.pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(ScriptImageRunner.STAMP), "png");
        packBoard(prim, sec, target);
        if (!ScriptImageRunner.BOARD_PROMPT.equals(r.getImagePrompt())) sr.update(r.getId(), x -> x.setImagePrompt(ScriptImageRunner.BOARD_PROMPT));
        sr.toReview(sr.references.findById(r.getId()).orElseThrow(), project, target, "ghép bảng (máy)", say);
        if (!project.isAutoApproveImages()) sr.approve(r.getId());
    }
    /** Như pack_env_board.py của PAM: góc chính trên, góc phụ dưới, mỗi góc 1920x1080 (cắt giữa nếu không đúng 16:9), khe trắng 30 px. */
    static void packBoard(Path primary, Path secondary, Path out) throws IOException {
        java.awt.image.BufferedImage board = new java.awt.image.BufferedImage(ScriptImageRunner.BOARD_W, 2 * ScriptImageRunner.BOARD_H + ScriptImageRunner.BOARD_GAP, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = board.createGraphics();
        try {
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, board.getWidth(), board.getHeight());
            drawView(g, primary, 0);
            drawView(g, secondary, ScriptImageRunner.BOARD_H + ScriptImageRunner.BOARD_GAP);
        } finally {
            g.dispose();
        }
        Files.createDirectories(out.getParent());
        if (!javax.imageio.ImageIO.write(board, "png", out.toFile())) throw new IOException("Không ghi được PNG " + out);
    }
    static void drawView(java.awt.Graphics2D g, Path file, int y) throws IOException {
        java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(file.toFile());
        if (im == null) throw new IOException("Không đọc được ảnh " + file.getFileName() + " (định dạng lạ)");
        int w = im.getWidth(), h = im.getHeight(), sx = 0, sy = 0, sw = w, sh = h;
        if ((long) w * ScriptImageRunner.BOARD_H > (long) h * ScriptImageRunner.BOARD_W) { sw = (int) Math.round(h * (double) ScriptImageRunner.BOARD_W / ScriptImageRunner.BOARD_H); sx = (w - sw) / 2; }
        else { sh = (int) Math.round(w * (double) ScriptImageRunner.BOARD_H / ScriptImageRunner.BOARD_W); sy = (h - sh) / 2; }
        g.drawImage(im, 0, y, ScriptImageRunner.BOARD_W, y + ScriptImageRunner.BOARD_H, sx, sy, sx + sw, sy + sh, null);
    }
    /**
     * PAM Seedance (18/12/2026): mã ảnh đầu vào nào chưa sẵn sàng thì trả câu báo (mã chờ), đủ cả thì null. Ảnh đầu vào phải có
     * trong dự án, đã có file và đã duyệt (không đang tạo lại / chờ duyệt), như ảnh gốc của trang phục.
     */
    String waitingInput(ScriptReference r, Map<String, ScriptReference> all) {
        for (String code : inputsOf(r, all.keySet())) {
            ScriptReference in = all.get(code);
            if (in == null) return "Không có ảnh đầu vào " + code + " trong dự án — nhập reference-prompts.xlsx của PAM hoặc thêm ảnh " + code;
            if (in.getImageStatus() == ImageStatus.FAILED && !sr.baseReady(in)) {
                return "Ảnh đầu vào " + code + " tạo lỗi — bấm Tạo lại ở mã " + code;
            }
            if (!sr.baseReady(in)) return "Chờ ảnh đầu vào " + code + " (đợt trước) được tạo và duyệt";
        }
        return null;
    }
    /**
     * Ảnh đầu vào chưa từng xếp hàng (NONE, chưa có ảnh dùng được) → tự xếp hàng tạo. 22/12/2026 dự án 277: bước trung gian PAM
     * (LOC-X.space / .primary / .secondary) không clip nào dùng nên "Tạo ảnh còn thiếu" bỏ qua → 218 ảnh góc quay chờ mãi.
     * Ảnh đầu vào tạo lỗi (FAILED) không tự gửi lại: báo để người dùng xem lỗi rồi bấm Tạo lại.
     */
    void queueMissingInputs(ScriptReference r, Map<String, ScriptReference> all) {
        for (String code : inputsOf(r, all.keySet())) {
            ScriptReference in = all.get(code);
            if (in == null || in.getImageStatus() != ImageStatus.NONE || sr.baseReady(in) || sr.active.containsKey(in.getId())) continue;
            boolean board = isBoard(in, all.keySet());
            if (!board && !in.isPamPlan() && (in.getImagePrompt() == null || in.getImagePrompt().isBlank())) continue;
            if (sr.references.moveImageIf(in.getId(), ImageStatus.NONE, ImageStatus.PENDING) > 0) {
                log.info("Tự xếp hàng ảnh đầu vào {} (cần cho {})", code, r.getCode());
            }
        }
    }
}
