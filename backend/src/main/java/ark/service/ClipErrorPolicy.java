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
 * Phân loại lỗi khi chạy clip: thử lại, chờ, tạm dừng dự án, báo lỗi dễ hiểu, kiểm duyệt.
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ClipErrorPolicy {
    private final ScriptRunner sr;

    ClipErrorPolicy(ScriptRunner sr) {
        this.sr = sr;
    }

    void handleError(Long clipId, ScriptProject project, Exception e) {
        String msg = GlobalExceptionHandler.describe(e);
        log.warn("Script clip {} error: {}", clipId, msg);
        if (e instanceof ark.service.access.SubmitUncertain u) {
            sr.sender.unsure(clipId, project, u);
            return;
        }
        // Muse / captcha nối tới Chrome trên máy: không nối được là Chrome hỏng, không phải mất mạng
        if (ark.service.access.SubmitUncertain.notSent(e) && project != null && !project.isMuse()) {
            if (!sr.network.online()) waitForNetwork(clipId, project);
            else hostUnreachable(clipId, project, msg);
            return;
        }
        if (e instanceof ScriptRunner.RefBlocked) {
            sr.requeue(clipId, msg);
            return;
        }
        if (e instanceof ark.service.veo.VeoGaveUp || e instanceof ark.integration.veo.VeoException) {
            sr.veoPart.handleVeoError(clipId, project, e);
            return;
        }
        if (e instanceof MuseService.Exhausted) {
            // hết lượt ở mọi tài khoản Muse: clip quay lại hàng chờ, dự án tạm dừng tới khi thêm tài khoản / có lượt mới
            sr.requeue(clipId, msg);
            sr.pause(project, msg);
            return;
        }
        if (e instanceof ark.integration.SubmitRefused || e instanceof ScriptRunner.Api888RefUnreadable || e instanceof ScriptRunner.Api888SubmitRejected) {
            sr.finish(clipId, ScriptClip.Status.FAILED, msg, true);
            return;
        }
        if (e instanceof InterruptedException && sr.cancelRequested.contains(clipId)) {
            sr.finish(clipId, ScriptClip.Status.CANCELLED, "Đã dừng theo yêu cầu", false);
            return;
        }
        if (e instanceof InterruptedException) {
            sr.requeue(clipId, "App dừng việc nền – chạy lại thì làm tiếp, clip đã gửi không gửi lại");
            if (!(e instanceof ark.service.access.WorkGate.Stopped)) Thread.currentThread().interrupt(); // sau khi ghi DB
            return;
        }
        if (e instanceof ScriptRunner.TaskFailed tf && tf.code.equals("PromptTooLong")) {
            sr.finish(clipId, ScriptClip.Status.FAILED, msg, true);
            return;
        }
        if (e instanceof ScriptRunner.TaskFailed tf && tf.code.equals("Api888Unstable") && project != null
                && !sr.api888Outage.clipExhausted(clipId)) {
            api888Unstable(clipId, project, msg);
            return;
        }
        if (e instanceof ScriptRunner.TaskFailed tf) {
            String code = tf.code.toLowerCase(Locale.ROOT);
            if (isOutputModeration(tf.code)) {
                // Kiểm duyệt video / audio ĐẦU RA: mỗi lần tạo cho kết quả khác → gửi task mới, tính 1 lần thử
                outputModeration(clipId, project, msg, tf.code);
                return;
            }
            if (code.contains("sensitive") || code.contains("privacy") || code.contains("risk") || code.contains("policy")
                    || code.contains("invalidparameter") || code.contains("inputimage") || code.contains("inputtext")) {
                sr.finish(clipId, ScriptClip.Status.FAILED, "Bị từ chối: " + msg + hint(code), true);
                sr.blockAnalyzer.analyzeLater(clipId, tf.code, msg);
            } else {
                transient_(clipId, project, ark.exception.PlainError.JOB_FAILED + msg, true);
            }
            return;
        }
        // Từ đây là lỗi lúc gửi (chưa có mã) hoặc lúc hỏi / tải: đã có mã thì luôn giữ, kể cả 404 – chỉ TaskFailed ở trên mới là hỏng thật
        if (e instanceof ark.integration.botsd.BotsdException be) {
            int s = be.status();
            if (s == 429) {
                int wait = be.retryAfterSeconds() != null ? Math.max(5, be.retryAfterSeconds()) : (int) ScriptRunner.COOLDOWN_SECONDS;
                sr.requeue(clipId, "BOTSD: gửi quá nhanh (429) – chờ " + wait + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(wait)));
            } else if (s == 409) {
                sr.requeue(clipId, "BOTSD: đã đạt giới hạn task đang chạy – chờ task trước xong rồi gửi tiếp");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(30)));
            } else if (s == 401) {
                sr.requeue(clipId, msg);
                sr.pause(project, "Đăng nhập BOTSD hết hạn / sai mật khẩu – vào Cài đặt › BOTSD đăng nhập lại rồi bấm Chạy");
            } else if (s == 402) {
                sr.requeue(clipId, msg);
                sr.pause(project, "Không đủ Point BOTSD – nạp thêm Point (hoặc chọn model / thời lượng rẻ hơn) rồi bấm Chạy");
            } else if (s == 404 || s == 410) {
                transient_(clipId, project, msg, false);
            } else if (s >= 500) {
                transient_(clipId, project, msg, false);
            } else {
                sr.finish(clipId, ScriptClip.Status.FAILED, msg, false);
            }
            return;
        }
        if (e instanceof ark.integration.boyesir.BoyesirException be) {
            int s = be.status();
            if (s == 429) {
                sr.requeue(clipId, "boyesir: gửi quá nhanh (429) – chờ " + ScriptRunner.COOLDOWN_SECONDS + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(ScriptRunner.COOLDOWN_SECONDS)));
            } else if (be.quota()) {
                sr.requeue(clipId, msg);
                sr.pause(project, "boyesir: không đủ số dư – nạp thêm trên boyesir.com (hoặc chọn model rẻ hơn) rồi bấm Chạy");
            } else if (s == 401 || s == 403) {
                sr.requeue(clipId, msg);
                sr.pause(project, "boyesir từ chối key (" + s + "): " + be.getMessage() + " – kiểm tra key trong Cài đặt › boyesir rồi bấm Chạy");
            } else if (s == 404 || s >= 500) {
                transient_(clipId, project, msg, false);
            } else {
                sr.finish(clipId, ScriptClip.Status.FAILED, "boyesir: " + be.getMessage(), false);
            }
            return;
        }
        if (e instanceof ark.integration.vipprompt.VippromptException ve) {
            int s = ve.status();
            if (s == 429) {
                int wait = ve.retryAfterSeconds() != null ? Math.max(5, ve.retryAfterSeconds()) : (int) ScriptRunner.COOLDOWN_SECONDS;
                sr.requeue(clipId, "Vipprompt: gửi quá nhanh (429) – chờ " + wait + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(wait)));
            } else if (ve.quota()) {
                sr.requeue(clipId, msg);
                sr.pause(project, "Vipprompt: hết 积分 – nạp thêm ở vipprompt.cn rồi bấm Chạy");
            } else if (s == 401 || s == 403) {
                sr.requeue(clipId, msg);
                sr.pause(project, "Vipprompt từ chối key (" + s + "): " + ve.getMessage() + " – kiểm tra key ở Tài khoản Seedance › Vipprompt rồi bấm Chạy");
            } else if (ve.moderation()) {
                sr.finish(clipId, ScriptClip.Status.FAILED, "Vipprompt chặn nội dung: " + ve.getMessage() + " – sửa prompt / ảnh rồi tạo lại", false);
            } else if (s == 404 || s == 410) {
                transient_(clipId, project, msg, false);
            } else if (s >= 500) {
                transient_(clipId, project, msg, false);
            } else {
                sr.finish(clipId, ScriptClip.Status.FAILED, "Vipprompt: " + ve.getMessage(), false);
            }
            return;
        }
        if (e instanceof ark.integration.oneroute.OneRouteException oe) {
            int s = oe.status();
            if (s == 429) {
                int wait = oe.retryAfterSeconds() != null ? Math.max(5, oe.retryAfterSeconds()) : (int) ScriptRunner.COOLDOWN_SECONDS;
                sr.requeue(clipId, "1Route: đang đủ việc / gửi quá nhanh (429) – chờ " + wait + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(wait)));
            } else if (oe.quota()) {
                sr.requeue(clipId, msg);
                sr.pause(project, "1Route: không đủ số dư / hạn mức key – nạp thêm rồi bấm Chạy");
            } else if (s == 401 || s == 403) {
                sr.requeue(clipId, msg);
                sr.pause(project, "1Route từ chối key (" + s + "): " + oe.getMessage() + " – kiểm tra key video ở Tài khoản Seedance › 1Route rồi bấm Chạy");
            } else if (oe.moderation()) {
                sr.finish(clipId, ScriptClip.Status.FAILED, "1Route chặn nội dung: " + oe.getMessage() + " – sửa prompt / ảnh rồi tạo lại", false);
            } else if (s == 404 || s == 410) {
                transient_(clipId, project, msg, false);
            } else if (s >= 500) {
                transient_(clipId, project, msg, false);
            } else {
                sr.finish(clipId, ScriptClip.Status.FAILED, "1Route: " + oe.getMessage(), false);
            }
            return;
        }
        if (e instanceof ark.integration.api888.Api888Exception ae) {
            int s = ae.status();
            String code = ae.code() == null ? "" : ae.code().toUpperCase(Locale.ROOT);
            if (s == 429) {
                int wait = ae.retryAfterSeconds() != null ? Math.max(5, ae.retryAfterSeconds()) : (int) ScriptRunner.COOLDOWN_SECONDS;
                sr.requeue(clipId, "888API: gửi quá nhanh (429) – chờ " + wait + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(wait)));
            } else if (ae.quota()) {
                sr.requeue(clipId, msg);
                sr.pause(project, "888API: không đủ số dư / hạn mức key – nạp thêm (hoặc chọn model rẻ hơn) rồi bấm Chạy");
            } else if (s == 401 || s == 403) {
                sr.requeue(clipId, msg);
                sr.pause(project, "888API từ chối key (" + s + "): " + ae.getMessage() + " – kiểm tra key trong Cài đặt › 888API và quyền model "
                        + (project == null ? "" : project.getApi888Model()) + " trên console, rồi bấm Chạy");
            } else if (code.contains("MODEL_RETIRED") || code.contains("MODEL_NOT_FOUND") || String.valueOf(ae.getMessage()).contains("已下架")) {
                sr.requeue(clipId, "888API đã gỡ model " + (project == null ? "" : project.getApi888Model()) + " – đổi model rồi chạy lại");
                sr.pause(project, "888API đã ngừng model " + (project == null ? "" : project.getApi888Model())
                        + " (model_retired, chưa tạo video, không tốn tiền) – vào Cấu hình chạy chọn model 888API khác rồi bấm Chạy");
            } else if (code.contains("RELAY_BUSY") || code.contains("RELAY_UNAVAILABLE") || code.contains("UNREACHABLE")) {
                transient_(clipId, project, msg, false); // 888API bận đọc ảnh – task chưa tạo, gửi lại sau
            } else if (code.contains("FAIL_TO_FETCH_TASK")) {
                // 888API mãi không lấy được trạng thái task ("生成服务未提供具体失败原因"; runApi888 đã xem lại ~10 phút).
                // Task có thể vẫn đang chạy và đã tính tiền → GIỮ mã task, lần thử sau xem tiếp đúng task đó, không gửi task mới
                transient_(clipId, project, "888API chưa lấy được trạng thái task sau ~10 phút (fail_to_fetch_task) – xem tiếp cùng task: " + msg, false);
            } else if (s == 404 || s == 410) {
                transient_(clipId, project, msg, false);
            } else if (s >= 500) {
                transient_(clipId, project, msg, false);
            } else {
                sr.finish(clipId, ScriptClip.Status.FAILED, "888API: " + ae.getMessage(), false);
            }
            return;
        }
        if (e instanceof ArkException ae) {

            String code = ae.code() == null ? "" : ae.code().toLowerCase(Locale.ROOT);
            if (ae.status() == 429 || code.contains("ratelimit") || code.contains("quota") || code.contains("overload")) {
                sr.requeue(clipId, "BytePlus giới hạn tốc độ (429) – chờ " + ScriptRunner.COOLDOWN_SECONDS + "s rồi gửi lại");
                if (project != null) sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(ScriptRunner.COOLDOWN_SECONDS)));
                return;
            }
            if (code.contains("modelnotopen")) {
                sr.requeue(clipId, msg);
                sr.pause(project, modelNotOpen(project == null ? "?" : project.getModel(), "video"));
                return;
            }
            if (ae.status() == 401 || ae.status() == 403 || code.contains("authentication")
                    || code.contains("accessdenied") || code.contains("overdue") || code.contains("apikey")) {
                sr.requeue(clipId, msg);
                sr.pause(project, "Lỗi tài khoản / quyền: " + msg + " – sửa trong Cài đặt hoặc bật model trên console rồi bấm Chạy");
                return;
            }
            if (ae.status() >= 500) {
                transient_(clipId, project, msg, false);
                return;
            }
            // asset:// đã bị xoá trên BytePlus (xoá group / dọn thư viện trên console) nhưng DB vẫn ghi Active
            List<String> gone = missingAssets(ae.getMessage());
            if (!gone.isEmpty() && sr.assetHeals.merge(clipId, 1, Integer::sum) <= ScriptRunner.MAX_ASSET_HEALS) {
                sr.forgetAssets(gone);
                sr.requeue(clipId, "Asset Virtual Portrait " + String.join(", ", gone)
                        + " đã bị xoá trên BytePlus – app bỏ asset cũ, đẩy lại ảnh trên máy rồi gửi lại clip");
                return;
            }
            if (code.contains("privacy") || code.contains("realperson")) {
                List<String> codes = blockRefs(clipId, ae.getMessage());
                if (!codes.isEmpty()) {
                    sr.requeue(clipId, "Chờ ảnh: " + String.join(", ", codes) + " có mặt người thật, BytePlus không nhận ảnh gửi trực tiếp");
                    return;
                }
            }
            sr.finish(clipId, ScriptClip.Status.FAILED, msg + hint(code), false);
            sr.blockAnalyzer.analyzeLater(clipId, ae.code(), msg);
            return;
        }
        if (e instanceof IllegalStateException) { // chưa có API key…
            sr.requeue(clipId, msg);
            sr.pause(project, msg);
            return;
        }
        if (e instanceof IllegalArgumentException) {
            sr.finish(clipId, ScriptClip.Status.FAILED, msg, false);
            return;
        }
        // Lỗi mạng / IO khác: thử lại, giữ taskId để chỉ theo dõi tiếp
        transient_(clipId, project, msg, false);
    }
    /**
     * "input image 'content[2]' 'content[3]' may contain real person" → content[0] là prompt, content[i] là Ảnh i
     * → đánh dấu các mã đó bị chặn để các clip khác dùng chung mã đứng chờ thay vì lỗi lần lượt.
     */
    List<String> blockRefs(Long clipId, String message) {
        ScriptClip c = sr.clips.findById(clipId).orElse(null);
        if (c == null || message == null) return List.of();
        List<String> refList = c.refList();
        List<String> codes = new ArrayList<>();
        java.util.regex.Matcher m = ScriptRunner.CONTENT_IDX.matcher(message);
        while (m.find()) {
            int i = Integer.parseInt(m.group(1));
            if (i >= 1 && i <= refList.size() && !codes.contains(refList.get(i - 1))) codes.add(refList.get(i - 1));
        }
        for (String code : codes) {
            sr.references.findByProjectIdAndCode(c.getProjectId(), code).ifPresent(r -> sr.references.setBlockedReason(r.getId(),
                    "Ảnh có mặt người thật – BytePlus chặn khi gửi trực tiếp (clip " + c.getCode() + ")"));
        }
        return codes;
    }
    /** Hướng dẫn khi tài khoản chưa bật model (HTTP 404 ModelNotOpen). */
    public static String modelNotOpen(String modelId, String what) {
        return "Tài khoản chưa bật model " + what + " " + modelId + ". Cách sửa: vào console.byteplus.com → ModelArk → "
                + "Model activation → tìm " + modelId + " → Activate rồi bấm Chạy lại; hoặc mở “Cấu hình chạy” chọn model "
                + "tài khoản đã bật (vd Seedance 2.0 mini) → Lưu cấu hình → Chạy.";
    }
    static String hint(String code) {
        if (code.contains("privacy") || code.contains("real")) {
            return " → ảnh có mặt người thật: đẩy ảnh nhân vật vào Virtual Portrait để dùng asset:// rồi làm lại clip";
        }
        return "";
    }
    /** "The specified asset asset-…-mh7gc is not found" → các asset ID BytePlus không còn. */
    static List<String> missingAssets(String message) {
        List<String> out = new ArrayList<>();
        if (message == null) return out;
        java.util.regex.Matcher m = ScriptRunner.MISSING_ASSET.matcher(message);
        while (m.find()) if (!out.contains(m.group(1))) out.add(m.group(1));
        return out;
    }
    /**
     * OutputVideoSensitiveContentDetected / OutputAudioSensitiveContentDetected: video hoặc audio vừa tạo bị kiểm duyệt chặn.
     * Kết quả mỗi lần tạo khác nhau nên thử lại có thể qua; bản quyền (.PolicyViolation) hay giả mạo giấy tờ (.DeepFake)
     * thì lặp lại y hệt → không tính là kiểm duyệt ngẫu nhiên.
     */
    static boolean isOutputModeration(String code) {
        if (code == null) return false;
        String c = code.toLowerCase(Locale.ROOT);
        return (c.startsWith("outputvideosensitivecontentdetected") || c.startsWith("outputaudiosensitivecontentdetected"))
                && !c.contains(".");
    }
    /** Gợi ý sửa khi kiểm duyệt đầu ra chặn mãi. */
    static String outputModerationHint(String code) {
        boolean audio = code != null && code.toLowerCase(Locale.ROOT).startsWith("outputaudio");
        return audio
                ? " → audio tạo ra bị chặn: sửa lời thoại / mô tả âm thanh trong prompt, hoặc tắt “Tạo âm thanh” trong Cấu hình chạy rồi làm lại clip"
                : " → video tạo ra bị kiểm duyệt chặn: làm dịu chi tiết bạo lực / hở hang / nhạy cảm trong prompt (hoặc ghi chú khi Làm lại) rồi chạy lại";
    }
    void outputModeration(Long clipId, ScriptProject project, String msg, String code) {
        int max = project == null ? 3 : project.getMaxAttempts();
        sr.updateClip(clipId, c -> {
            c.setAttempt(c.getAttempt() + 1);
            c.setTaskId(null);
            if (c.getAttempt() < max) {
                c.setStatus(ScriptClip.Status.PENDING);
                c.setError("Kết quả bị kiểm duyệt chặn (lần " + c.getAttempt() + "/" + max + "), tạo lại task mới: " + msg);
            } else {
                c.setStatus(ScriptClip.Status.FAILED);
                c.setError("Bị kiểm duyệt chặn cả " + max + " lần: " + msg + outputModerationHint(code));
                c.setFinishedAt(Instant.now());
            }
        });
        if (sr.clips.findById(clipId).map(c -> c.getStatus() == ScriptClip.Status.FAILED).orElse(false)) {
            sr.blockAnalyzer.analyzeLater(clipId, code, msg); // chặn hẳn → chỉ ra đoạn nghi vấn bằng tiếng Việt
        }
    }
    /** 888API trục trặc: task đã chết → clip về hàng chờ (không trừ lần thử), cả dự án nghỉ rồi gửi lại; mãi không được thì tạm dừng. */
    void api888Unstable(Long clipId, ScriptProject project, String msg) {
        Api888Outage.Decision d = sr.api888Outage.failed(project.getId(), project.getApi888Model(), Instant.now());
        // nghỉ / tạm dừng dự án TRƯỚC rồi mới trả clip về hàng chờ, không thì bộ điều phối kịp gửi lại ngay
        // (project là bản chụp lúc bắt đầu chạy clip: người dùng đã đổi model thì không bắt model mới nghỉ theo)
        boolean sameModel = sr.projects.findById(project.getId())
                .map(p -> p.isApi888() && java.util.Objects.equals(p.getApi888Model(), project.getApi888Model())).orElse(false);
        if (!sameModel) {
            log.info("Clip {}: dự án đã đổi khỏi model {} – không nghỉ", clipId, project.getApi888Model());
        } else if (d.until() != null) {
            sr.updateProject(project.getId(), p -> p.setCooldownUntil(d.until()));
        } else {
            sr.pause(project, "Model " + project.getApi888Model() + " trên 888API vẫn trục trặc sau nhiều lần chờ"
                    + " – đổi model 888API khác trong Cấu hình chạy, hoặc đợi rồi bấm Chạy");
        }
        sr.updateClip(clipId, c -> {
            c.setTaskId(null);
            c.setStatus(ScriptClip.Status.PENDING);
            c.setError(d.until() == null ? msg : !sameModel ? msg + " – gửi lại bằng model mới" : msg + " – app nghỉ rồi tự gửi lại (đợt " + d.round() + "/" + Api888Outage.WAITS.length
                    + ", không trừ lần thử)");
        });
    }
    /** Chắc chắn chưa tới máy chủ: cả hàng đứng chờ rồi tự chạy tiếp, không trừ lần thử. */
    static final String NO_NETWORK = "Đang mất mạng";

    private void waitForNetwork(Long clipId, ScriptProject project) {
        sr.updateProject(project.getId(), p -> p.setCooldownUntil(Instant.now().plusSeconds(NETWORK_WAIT_SECONDS)));
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.PENDING);
            c.setError(c.getTaskId() == null ? NO_NETWORK + " – clip chưa gửi, chưa tốn tiền. Có mạng là app tự gửi, không cần bấm gì."
                    : NO_NETWORK + " – clip đã gửi, có mạng là app tự lấy video về, không gửi lại.");
        });
    }
    static final long NETWORK_WAIT_SECONDS = 10;
    /**
     * Máy có mạng mà riêng nơi này không tới được. Đã có mã: chỉ clip này thử lại (link tải của nó hỏng), hàng chạy tiếp.
     * Chưa gửi: nhà cung cấp đang hỏng nên nghỉ một nhịp, không thì hết lần thử trong vài giây.
     */
    private void hostUnreachable(Long clipId, ScriptProject project, String msg) {
        if (sr.clips.findById(clipId).map(c -> c.getTaskId() == null).orElse(false)) {
            sr.updateProject(project.getId(), p -> p.setCooldownUntil(sr.restUntil(clipId)));
        } else {
            sr.rest(clipId);
        }
        transient_(clipId, project, msg, false);
    }
    void transient_(Long clipId, ScriptProject project, String msg, boolean taskDead) {
        int max = project == null ? 3 : project.getMaxAttempts();
        sr.updateClip(clipId, c -> {
            c.setAttempt(c.getAttempt() + 1);
            if (taskDead) c.setTaskId(null);
            if (c.getAttempt() < max) {
                c.setStatus(ScriptClip.Status.PENDING);
                c.setError("Lỗi tạm thời (lần " + c.getAttempt() + "/" + max + "), sẽ thử lại: " + msg);
            } else {
                c.setStatus(ScriptClip.Status.FAILED);
                c.setError("Hết " + max + " lần thử: " + msg + (c.getTaskId() == null ? "" : ScriptRunner.KEPT));
                c.setFinishedAt(Instant.now());
            }
        });
    }
}
