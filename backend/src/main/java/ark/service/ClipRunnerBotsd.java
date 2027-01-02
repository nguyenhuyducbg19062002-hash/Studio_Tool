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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chạy clip bằng BOTSD: dựng payload, gửi job, theo dõi tới khi có video.
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ClipRunnerBotsd {
    private final ScriptRunner sr;

    ClipRunnerBotsd(ScriptRunner sr) {
        this.sr = sr;
    }

    void runBotsd(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        BotsdService.BotsdModel m = BotsdService.model(project.getBotsdModel());
        String jobId;
        if (clip.getTaskId() == null) {
            Map<String, Object> payload = botsdPayload(clip, project, m);
            say.accept("Đang gửi task lên BOTSD (" + m.name() + ", " + payload.get("seconds") + "s)…");
            jobId = submitBotsd(clipId, m, payload, say);
        } else {
            jobId = clip.getTaskId().substring(ScriptRunner.BOTSD_PREFIX.length());
            say.accept("Theo dõi tiếp task BOTSD " + jobId);
        }

        long nextPoll = 0;
        int netErrors = 0;
        while (true) {
            if (sr.halted(clipId)) {
                sr.throwIfStopped(clipId);
                sr.finish(clipId, ScriptClip.Status.CANCELLED,
                        "Đã dừng theo dõi – BOTSD không có lệnh huỷ nên task " + jobId + " vẫn chạy trên BOTSD (Point đã trừ)", false);
                return;
            }
            if (System.currentTimeMillis() >= nextPoll) {
                Map<String, Object> r;
                try {
                    r = sr.botsd.job(jobId);
                    netErrors = 0;
                } catch (ark.integration.botsd.BotsdException e) {
                    if (e.status() != 429 && e.status() < 500) throw e;
                    int wait = e.retryAfterSeconds() != null ? e.retryAfterSeconds() : 30;
                    say.accept("BOTSD bận (" + e.status() + "), xem lại tiến độ sau " + wait + "s");
                    nextPoll = System.currentTimeMillis() + wait * 1000L;
                    continue;
                } catch (IOException e) {
                    // Lỗi mạng khi xem tiến độ: không tạo task mới, chỉ xem lại đúng job này
                    if (++netErrors > 20) throw e;
                    say.accept("Lỗi mạng khi xem tiến độ (" + netErrors + "), thử lại sau 20s…");
                    nextPoll = System.currentTimeMillis() + 20_000;
                    continue;
                }
                Object job = Json.path(r, "job");
                String message = Json.str(job, "message");
                if (Boolean.TRUE.equals(Json.path(job, "failed"))) {
                    throw new ScriptRunner.TaskFailed("BotsdFailed", "BOTSD báo lỗi: " + (message == null ? Json.str(job, "status") : message));
                }
                if (Boolean.TRUE.equals(Json.path(job, "videoReady"))) break;
                Object pct = Json.path(job, "progressPercent");
                say.accept("BOTSD: " + (message != null ? message : Json.str(job, "status")) + (pct != null ? " (" + pct + "%)" : ""));
                nextPoll = System.currentTimeMillis() + ScriptRunner.BOTSD_POLL_MS;
            }
            Thread.sleep(1000);
        }

        Path target = sr.freeTarget(project, clip, "mp4");
        say.accept("Đang tải video từ BOTSD…");
        sr.botsd.download(jobId, target);
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "botsd-" + m.id(), clip.getPrompt(),
                ScriptRunner.BOTSD_PREFIX + jobId);
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }
    /** Payload /api/web/create (chưa có clientToken): ảnh tham chiếu theo đúng thứ tự clip, base64 không tiền tố data:. */
    Map<String, Object> botsdPayload(ScriptClip clip, ScriptProject project, BotsdService.BotsdModel m) throws IOException {
        String prompt = clip.getPrompt();
        int maxLen = m.id().startsWith("sd25") ? 15_000 : 20_000;
        if (prompt.length() > maxLen) {
            throw new IllegalArgumentException("Prompt " + prompt.length() + " ký tự > tối đa " + maxLen + " của " + m.name() + " trên BOTSD");
        }
        List<String> codes = clip.refList();
        if (codes.size() > m.maxImages()) {
            throw new IllegalArgumentException(m.name() + " chỉ nhận tối đa " + m.maxImages() + " ảnh, clip có " + codes.size()
                    + " ảnh – đổi model BOTSD trong Cấu hình chạy");
        }
        Map<String, ScriptReference> refs = sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<Map<String, Object>> images = new ArrayList<>();
        for (String code : codes) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = sr.fileLibrary.get(r.getFileId());
            Path path = sr.fileLibrary.pathOf(f);
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy – BOTSD cần file ảnh");
            }
            String name = path.getFileName().toString();
            if (Files.size(path) > ScriptRunner.MAX_IMAGE_BYTES) throw new IllegalArgumentException("Ảnh " + name + " của mã " + code + " > 30 MB");
            byte[] bytes = Files.readAllBytes(path);
            String mime = ScriptRunner.imageMime(bytes, name);
            if (mime == null) throw new IllegalArgumentException("Ảnh " + name + " của mã " + code + ": BOTSD chỉ nhận jpg / png / webp");
            // Tên file khớp định dạng thật (vd ảnh PNG đặt đuôi .jpg)
            String ext = switch (mime) {
                case "image/png" -> ".png";
                case "image/webp" -> ".webp";
                default -> ".jpg";
            };
            Map<String, Object> img = new java.util.LinkedHashMap<>();
            img.put("name", name.replaceFirst("\\.[^.]+$", "") + ext);
            img.put("type", mime);
            img.put("durationMs", 0);
            img.put("data", java.util.Base64.getEncoder().encodeToString(bytes));
            img.put("clientId", code);
            images.add(img);
        }
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("prompt", prompt);
        body.put("model", m.id());
        body.put("seconds", BotsdService.seconds(m, clip.getDuration()));
        body.put("ratio", project.getRatio());
        body.put("resolution", project.getBotsdResolution());
        body.put("images", images);
        String rp = project.getBotsdRealPerson();
        if (!"OFF".equals(rp)) {
            if (images.isEmpty()) throw new IllegalArgumentException("Chế độ người thật của BOTSD cần ít nhất một ảnh tham chiếu");
            body.put("DEEP".equals(rp) ? "realPersonDeepMode" : "realPersonMode", true);
        }
        return body;
    }
    /**
     * Gửi task BOTSD (lần lượt từng task). Lỗi mạng / hết giờ chờ phản hồi thì chưa chắc BOTSD đã nhận: so lịch sử trước và
     * sau – có đúng một task mới thì nhận task đó; không có thì gửi lại an toàn (lỗi tạm thời); không xác định được thì
     * tạm dừng dự án để người dùng kiểm tra, không tự gửi lại (tránh trừ Point 2 lần).
     */
    String submitBotsd(Long clipId, BotsdService.BotsdModel m, Map<String, Object> payload, Consumer<String> say) throws Exception {
        synchronized (sr.botsdCreateLock) {
            return sr.send(clipId, "BOTSD · " + m.id(), () -> ScriptRunner.BOTSD_PREFIX + submitBotsd(payload, say))
                    .substring(ScriptRunner.BOTSD_PREFIX.length());
        }
    }
    private String submitBotsd(Map<String, Object> payload, Consumer<String> say) throws Exception {
        Set<String> before = null;
        try {
            before = botsdJobIds(sr.botsd.history());
        } catch (Exception e) {
            log.debug("Không đọc được lịch sử BOTSD trước khi gửi: {}", GlobalExceptionHandler.describe(e));
        }
        try {
            Map<String, Object> r = sr.botsd.create(payload);
            String id = Json.str(r, "job", "id");
            if (id == null || id.isBlank()) throw new IllegalStateException("BOTSD không trả về job.id – kiểm tra lịch sử BOTSD rồi bấm Chạy");
            return id;
        } catch (ark.integration.botsd.BotsdException e) {
            throw e; // BOTSD đã trả lời rõ ràng (task không được tạo)
        } catch (IOException e) {
            say.accept("Mất kết nối khi gửi – kiểm tra lịch sử BOTSD xem task đã được nhận chưa…");
            Thread.sleep(5000);
            Set<String> after;
            try {
                after = botsdJobIds(sr.botsd.history());
            } catch (Exception e2) {
                after = null;
            }
            if (before != null && after != null) {
                after.removeAll(before);
                if (after.size() == 1) {
                    String id = after.iterator().next();
                    log.info("BOTSD đã nhận task {} dù mất kết nối khi gửi", id);
                    return id;
                }
                if (after.isEmpty()) throw e; // chưa nhận → thử lại như lỗi mạng thường
            }
            throw new IllegalStateException("Không chắc BOTSD đã nhận clip (mất kết nối khi gửi: "
                    + GlobalExceptionHandler.describe(e) + ") – xem lịch sử trên botsd.pro, tránh trừ Point 2 lần, rồi bấm Chạy");
        }
    }
    static Set<String> botsdJobIds(List<?> jobs) {
        Set<String> ids = new java.util.HashSet<>();
        for (Object j : jobs) {
            String id = Json.str(j, "id");
            if (id != null) ids.add(id);
        }
        return ids;
    }
}
