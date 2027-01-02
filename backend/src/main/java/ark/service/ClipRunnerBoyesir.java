package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.ArkException;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.integration.byteplus.VideoGenerator;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import jakarta.annotation.PreDestroy;
import ark.service.access.SubmitUncertain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chạy clip bằng boyesir.com.
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class ClipRunnerBoyesir {
    private final ScriptRunner sr;

    ClipRunnerBoyesir(ScriptRunner sr) {
        this.sr = sr;
    }

    /** Lý do thất bại do nội dung (người thật, nhạy cảm, vi phạm) – gửi lại cũng bị từ chối. */
    static boolean boyesirContent(String reason) {
        String s = String.valueOf(reason).toLowerCase(Locale.ROOT);
        return java.util.regex.Pattern.compile("真实人物|真人|敏感|违规|违禁|审核|不合规|未通过|色情|暴力|政治|版权|sensitive|policy|moderation"
                + "|real person|nsfw|copyright|violat").matcher(s).find();
    }
    void runBoyesir(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        BoyesirService.Model m = sr.boyesir.model(project.getBoyesirModel());
        ark.integration.boyesir.BoyesirClient client = sr.boyesir.client();
        String taskId;
        if (clip.getTaskId() == null) {
            Map<String, Object> body = sr.boyesir.payload(boyesirRequest(clip, project, m), say);
            say.accept("Đang gửi task lên boyesir (" + m.id() + ", " + body.get("duration") + "s)…");
            taskId = sr.send(clipId, "boyesir · " + m.id(), () -> ScriptRunner.BOYESIR_PREFIX + submitBoyesir(client, body))
                    .substring(ScriptRunner.BOYESIR_PREFIX.length());
        } else {
            taskId = clip.getTaskId().substring(ScriptRunner.BOYESIR_PREFIX.length());
            say.accept("Theo dõi tiếp task boyesir " + taskId);
        }
        BoyesirService.Outcome o;
        try {
            o = sr.boyesir.await(client, taskId, say, () -> sr.halted(clipId));
        } catch (BoyesirService.BoyesirTaskFailed e) {
            throw new ScriptRunner.TaskFailed(boyesirContent(e.getMessage()) ? "BoyesirSensitive" : "BoyesirFailed", e.getMessage());
        }
        if (o.cancelled()) {
            sr.throwIfStopped(clipId);
            sr.finish(clipId, ScriptClip.Status.CANCELLED,
                    "Đã dừng theo dõi – boyesir không có lệnh huỷ nên task " + taskId + " vẫn chạy trên boyesir", false);
            return;
        }
        Path target = sr.freeTarget(project, clip, "mp4");
        say.accept("Đang tải video từ boyesir…");
        for (int attempt = 1; ; attempt++) { // video đã trả tiền, boyesir chỉ giữ ~2 giờ: tải lỗi thì thử lại vài lần (25/12/2026)
            try {
                client.download(o.url(), target);
                break;
            } catch (java.io.IOException e) {
                if (attempt >= 4) throw e;
                say.accept("Tải video lỗi (" + e.getMessage() + ") – thử lại lần " + (attempt + 1) + " sau " + 15 * attempt + "s…");
                Thread.sleep(15_000L * attempt);
            }
        }
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "boyesir-" + m.id(), clip.getPrompt(),
                ScriptRunner.BOYESIR_PREFIX + taskId);
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }
    /** Ảnh tham chiếu theo đúng thứ tự clip (Ảnh 1, 2…) – file trên máy, BoyesirService tự tải lên lấy link. */
    BoyesirService.VideoRequest boyesirRequest(ScriptClip clip, ScriptProject project, BoyesirService.Model m) {
        List<String> codes = clip.refList();
        if (codes.size() > BoyesirService.MAX_IMAGES) {
            throw new IllegalArgumentException("boyesir nhận tối đa " + BoyesirService.MAX_IMAGES + " ảnh mỗi clip, clip có " + codes.size() + " ảnh");
        }
        Map<String, ScriptReference> refs = sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<Object> images = new ArrayList<>();
        for (String code : codes) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = sr.fileLibrary.get(r.getFileId());
            Path path = sr.fileLibrary.pathOf(f);
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy");
            images.add(path);
        }
        return new BoyesirService.VideoRequest(m.id(), clip.getPrompt(), clip.getDuration(), project.getRatio(), project.getBoyesirResolution(),
                project.isGenerateAudio(), images, List.of(), List.of(), null, null);
    }
    /**
     * Gửi task boyesir. Không kết nối được (chưa gửi) → lỗi mạng thường, thử lại an toàn; mất kết nối sau khi đã gửi → tạm dừng
     * dự án cho người dùng kiểm tra lịch sử (tránh trả tiền 2 lần).
     */
    String submitBoyesir(ark.integration.boyesir.BoyesirClient client, Map<String, Object> body) throws Exception {
        try {
            return sr.boyesir.submit(client, body);
        } catch (ark.integration.boyesir.BoyesirException e) {
            if (e.status() >= 500 && !e.quota()) throw SubmitUncertain.of("boyesir", "lịch sử trên boyesir.com/console", e);
            throw e;
        } catch (java.net.ConnectException | java.nio.channels.UnresolvedAddressException e) {
            throw new IOException("Không kết nối được boyesir: " + GlobalExceptionHandler.describe(e), e);
        } catch (IOException e) {
            throw SubmitUncertain.of("boyesir", "lịch sử trên boyesir.com/console", e);
        }
    }
}
