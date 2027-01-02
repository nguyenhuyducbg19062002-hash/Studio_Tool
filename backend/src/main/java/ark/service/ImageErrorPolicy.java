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
 * Phân loại lỗi khi tạo ảnh tham chiếu: thử lại / chờ / báo lỗi, nhận biết lỗi mạng và kiểm duyệt.
 * Tách từ ScriptImageRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ImageErrorPolicy {
    private final ScriptImageRunner sr;

    ImageErrorPolicy(ScriptImageRunner sr) {
        this.sr = sr;
    }

    void handleError(Long refId, ScriptProject project, Exception e) {
        String msg = GlobalExceptionHandler.describe(e);
        boolean busy = e instanceof ark.integration.flow.FlowException bfe && bfe.kind() == ark.integration.flow.FlowErrors.Kind.BUSY;
        // chuỗi "chặn tạm liền nhau" đứt khi gặp lỗi khác (trừ bị ngắt) → lần chặn sau đếm lại từ 1
        if (!busy && !(e instanceof InterruptedException)) sr.busyCount.remove(refId);
        log.warn("Reference image {} error: {}", refId, msg);
        if (e instanceof ark.service.access.SubmitUncertain u) {
            log.warn("Ảnh {}: không chắc đã gửi – {}", refId, u.detail());
            sr.fail(refId, msg);
            sr.update(refId, x -> {
                if (x.getSendingAt() == null) x.setSendingAt(Instant.now());
            });
            return;
        }
        if (e instanceof ark.integration.SubmitRefused) {
            sr.fail(refId, msg);
            return;
        }
        int max = project == null ? 3 : project.getMaxAttempts();
        if (e instanceof InterruptedException) {
            sr.update(refId, x -> x.setImageStatus(ImageStatus.PENDING));
            if (!(e instanceof ark.service.access.WorkGate.Stopped)) Thread.currentThread().interrupt(); // sau khi ghi DB
            return;
        }
        if (e instanceof ark.service.veo.VeoGaveUp) { // hết tài khoản Google
            sr.fail(refId, msg);
            return;
        }
        if (e instanceof ark.integration.flow.FlowException fe) {
            ark.integration.flow.FlowErrors.Explanation x = ark.integration.flow.FlowErrors.explain(fe);
            String why = "Google Flow: " + x.title() + (x.hint().isEmpty() ? "" : " – " + x.hint()) + " (" + fe.getMessage() + ")";
            if (fe.kind() == ark.integration.flow.FlowErrors.Kind.BUSY) {
                // Google chặn tạm vì gửi dồn dập (THROTTLED / UNUSUAL_ACTIVITY…): không tính vào số lần thử thật, tạm ngưng gửi
                // ảnh mới của dự án (nghỉ tăng dần, hạ còn THROTTLED_PARALLEL ảnh cùng lúc) rồi tự tạo lại.
                // Có trần MAX_BUSY_RETRIES: trước đây không trần → một mã lặp mãi mỗi ~55s (09/12/2026, CHAR-ELEANOR-1 40 lần / 37 phút).
                int n = sr.busyCount.merge(refId, 1, Integer::sum);
                long wait = ScriptImageRunner.BUSY_COOLDOWN_SECONDS;
                if (project != null) {
                    // một đợt (nhiều ảnh song song cùng bị chặn trong lúc dự án đang nghỉ) chỉ tính một lần: trước đây 20 ảnh hỏng cùng
                    // giây đẩy chuỗi lên 20 → nghỉ thẳng 300s ngay lần đầu
                    Instant now0 = Instant.now(), cd0 = sr.cooldown.get(project.getId());
                    int streak = cd0 != null && cd0.isAfter(now0)
                            ? sr.projectBusy.getOrDefault(project.getId(), 1)
                            : sr.projectBusy.merge(project.getId(), 1, Integer::sum);
                    sr.rampLimit.put(project.getId(), ScriptImageRunner.THROTTLED_PARALLEL);
                    wait = Math.min(ScriptImageRunner.BUSY_COOLDOWN_MAX_SECONDS, ScriptImageRunner.BUSY_COOLDOWN_SECONDS << Math.min(4, streak - 1));
                    Instant until = Instant.now().plusSeconds(wait);
                    sr.cooldown.merge(project.getId(), until, (a, b) -> a.isAfter(b) ? a : b);
                }
                if (n >= ScriptImageRunner.MAX_BUSY_RETRIES) {
                    sr.busyCount.remove(refId);
                    sr.fail(refId, "Google chặn tạm " + n + " lần liền (" + fe.code() + ") – nghỉ vài phút, hạ Chạy song song / thêm tài khoản Google rồi bấm Tạo lại");
                    return;
                }
                long w = wait;
                sr.update(refId, r -> {
                    r.setImageStatus(ImageStatus.PENDING);
                    r.setImageError("Google đang chặn tạm vì gửi dồn dập – tự tạo lại sau " + w + "s (lần " + n + "/" + ScriptImageRunner.MAX_BUSY_RETRIES
                            + ", tạm gửi tối đa " + ScriptImageRunner.THROTTLED_PARALLEL + " ảnh cùng lúc)");
                });
                return;
            }
            if (fe.retryable()) sr.retryOrFail(refId, max, why);
            else sr.fail(refId, why);
            return;
        }
        if (e instanceof ArkException ae) {
            String code = ae.code() == null ? "" : ae.code().toLowerCase(Locale.ROOT);
            if (ae.status() == 429 || code.contains("ratelimit") || code.contains("quota") || code.contains("overload")) {
                if (project != null) sr.cooldown.put(project.getId(), Instant.now().plusSeconds(ScriptImageRunner.COOLDOWN_SECONDS));
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("BytePlus giới hạn tốc độ (429) – chờ " + ScriptImageRunner.COOLDOWN_SECONDS + "s rồi tạo lại");
                });
                return;
            }
            if (code.contains("modelnotopen") || ae.status() == 401 || ae.status() == 403) {
                // Lỗi tài khoản: các mã khác cũng sẽ lỗi y hệt → dừng cả hàng đợi ảnh của dự án
                String why = code.contains("modelnotopen") && project != null
                        ? ClipErrorPolicy.modelNotOpen(ScriptImageRunner.model(project).id(), "ảnh") : "Lỗi tài khoản / quyền: " + msg;
                sr.fail(refId, why);
                if (project != null) {
                    for (ScriptReference other : sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId())) {
                        if (other.getImageStatus() == ImageStatus.PENDING) {
                            sr.update(other.getId(), x -> {
                                x.setImageStatus(ImageStatus.NONE);
                                x.setImageError("Đã dừng hàng đợi: " + why);
                            });
                        }
                    }
                }
                return;
            }
            if (ae.status() >= 500) {
                sr.retryOrFail(refId, max, msg);
                return;
            }
            sr.fail(refId, msg + (code.contains("sensitive") || code.contains("risk") ? " → sửa prompt rồi tạo lại" : ""));
            return;
        }
        if (e instanceof ark.integration.vipprompt.VippromptException ve) {
            if (ve.status() == 429) { // quá nhanh: chưa tạo ảnh → chờ rồi tạo lại, không tính lần thử
                long wait = ve.retryAfterSeconds() != null ? Math.max(10, ve.retryAfterSeconds()) : ScriptImageRunner.COOLDOWN_SECONDS;
                if (project != null) sr.cooldown.put(project.getId(), Instant.now().plusSeconds(wait));
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("Vipprompt đang bận (429) – chờ " + wait + "s rồi tạo lại");
                });
                return;
            }
            if (ve.quota()) {
                sr.fail(refId, "Vipprompt: hết 积分 – nạp thêm ở vipprompt.cn rồi tạo lại");
                return;
            }
            if (ve.status() >= 500 || ve.status() == 422 && !ve.moderation()) {
                if (project != null) sr.cooldown.merge(project.getId(), Instant.now().plusSeconds(30), (a, b) -> a.isAfter(b) ? a : b);
                sr.retryOrFail(refId, max, ve.getMessage());
                return;
            }
            sr.fail(refId, "Vipprompt: " + ve.getMessage() + (ve.status() == 401 || ve.status() == 403
                    ? " – kiểm tra key ở Tài khoản Seedance › Vipprompt" : ve.moderation() ? " → sửa prompt rồi tạo lại" : ""));
            return;
        }
        if (e instanceof ark.integration.oneroute.OneRouteException oe) {
            if (oe.status() == 429) { // hết hạn mức đồng thời: chưa tạo ảnh → chờ rồi tạo lại, không tính lần thử
                long wait = oe.retryAfterSeconds() != null ? Math.max(10, oe.retryAfterSeconds()) : ScriptImageRunner.COOLDOWN_SECONDS;
                if (project != null) sr.cooldown.put(project.getId(), Instant.now().plusSeconds(wait));
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("1Route đang đủ việc (429) – chờ " + wait + "s rồi tạo lại");
                });
                return;
            }
            if (oe.quota()) {
                // 23/12/2026: gửi ~50 ảnh cùng lúc → 30 job "insufficient balance" trong 2 phút rồi ảnh lại ra bình thường (1Route giữ
                // tiền trước cho từng job). Job lỗi không tính tiền → cả dự án nghỉ 90s rồi thử lại, hết lần thử mới báo lỗi.
                if (project != null) sr.cooldown.merge(project.getId(), Instant.now().plusSeconds(90), (a, b) -> a.isAfter(b) ? a : b);
                sr.retryOrFail(refId, max, "1Route báo không đủ số dư (có thể do nhiều ảnh cùng giữ tiền một lúc) – nghỉ 90s; "
                        + "hết lần thử thì nạp thêm hoặc giảm Luồng tạo ảnh");
                return;
            }
            if (oe.status() >= 500) { // 5xx / 524 Cloudflare: 1Route quá tải tạm thời → thử lại
                if (project != null) sr.cooldown.merge(project.getId(), Instant.now().plusSeconds(60), (a, b) -> a.isAfter(b) ? a : b);
                sr.retryOrFail(refId, max, "1Route quá tải (" + oe.getMessage() + ") – nghỉ 60s rồi thử lại; hay bị thì giảm Luồng tạo ảnh");
                return;
            }
            if (oe.status() == 422 && !oe.moderation()) {
                // job chạy xong nhưng lỗi phía 1Route (Upstream image request failed / GPT trả chữ thay vì ảnh) – không tính tiền → thử lại
                sr.retryOrFail(refId, max, oe.getMessage());
                return;
            }
            sr.fail(refId, "1Route: " + oe.getMessage() + (oe.status() == 401 || oe.status() == 403
                    ? " – kiểm tra key ảnh 1Route ở Tài khoản Seedance › 1Route"
                    : oe.moderation() ? " → OpenAI từ chối prompt này (invalid_prompt): sửa / rút gọn prompt rồi tạo lại,"
                            + " hoặc đổi nguồn ảnh sang BytePlus / 888API" : ""));
            return;
        }
        if (e instanceof ark.integration.api888.Api888Exception ae) {
            if (ae.status() == 429) { // gửi quá nhanh: chưa tạo ảnh → chờ rồi tự tạo lại, không tính lần thử
                long wait = ae.retryAfterSeconds() != null ? Math.max(10, ae.retryAfterSeconds()) : ScriptImageRunner.COOLDOWN_SECONDS;
                if (project != null) {
                    sr.cooldown.put(project.getId(), Instant.now().plusSeconds(wait));
                    // hết nghỉ thì không dồn lại đủ Chạy song song: từ THROTTLED_PARALLEL, mỗi ảnh tạo được +1 (như Google Flow)
                    sr.rampLimit.put(project.getId(), ScriptImageRunner.THROTTLED_PARALLEL);
                }
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("888API báo gửi quá nhanh (429) – chờ " + wait + "s rồi tạo lại");
                });
                return;
            }
            if (Api888Service.TASK_EXPIRED.equals(ae.code())) { // task hết hạn trong hàng chờ 888API: chưa tạo ảnh → tự gửi lại
                if (project != null) sr.cooldown.merge(project.getId(), Instant.now().plusSeconds(30), (a, b) -> a.isAfter(b) ? a : b);
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("888API xếp hàng quá 15 phút, huỷ trước khi chạy (chưa tạo ảnh) – tự gửi lại");
                });
                return;
            }
            if (guardrail(ae)) { // 22/12/2026: GPT Image chặn nhầm prompt bình thường (LOC-LINDEN-LIVING-ROOM.space) – lần sau thường qua
                String m = "GPT Image chặn nhầm prompt (bộ lọc an toàn của OpenAI, tự ghi “please retry”)";
                sr.update(refId, x -> {
                    int n = x.getImageAttempt() + 1;
                    x.setImageAttempt(n);
                    if (n < max) {
                        x.setImageStatus(ImageStatus.PENDING);
                        x.setImageError(m + " – tự thử lại (lần " + n + "/" + max + ")");
                    } else {
                        x.setImageStatus(ImageStatus.FAILED);
                        x.setImageError(m + " – đã thử " + max + " lần: sửa bớt chữ dễ bị hiểu nhầm trong prompt (khoá, chốt, ẩn, máu, vũ khí…) "
                                + "hoặc đổi model ảnh (Gemini / Seedream) rồi bấm Tạo lại");
                    }
                });
                return;
            }
            // Tạo ảnh 888API tính tiền và có thể đã tạo dù báo lỗi (5xx / hết giờ) → không tự gửi lại, để người dùng bấm Tạo lại
            sr.fail(refId, "888API: " + ae.getMessage() + (ae.status() == 401 || ae.status() == 402 || ae.status() == 403
                    ? " – kiểm tra key / số dư ở Cài đặt › 888API" : ae.status() >= 500 ? " – có thể đã tạo, kiểm tra lịch sử 888API rồi bấm Tạo lại" : ""));
            return;
        }
        if (e instanceof IllegalArgumentException || e instanceof IllegalStateException) {
            sr.fail(refId, msg);
            return;
        }
        // Lỗi mạng (18/12/2026: 888API quá tải gửi GOAWAY / ngắt bắt tay, VPN bật tắt làm đứt kết nối): trước đây thử lại ngay → 3 lần thử
        // cháy trong vài giây. Giờ cả dự án nghỉ NETWORK_PAUSE_SECONDS rồi mới gửi tiếp; lỗi chắc chắn chưa tới máy chủ (không nối được,
        // bắt tay hỏng, bị chặn cổng) thì chưa tạo ảnh, chưa tốn tiền → không tính lần thử.
        ScriptImageRunner.Network net = network(e);
        if (net != ScriptImageRunner.Network.NONE) {
            if (project != null) sr.cooldown.merge(project.getId(), Instant.now().plusSeconds(ScriptImageRunner.NETWORK_PAUSE_SECONDS), (a, b) -> a.isAfter(b) ? a : b);
            if (net == ScriptImageRunner.Network.NOT_SENT) {
                sr.update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("Mạng / 888API chưa nhận yêu cầu (" + msg + ") – nghỉ " + ScriptImageRunner.NETWORK_PAUSE_SECONDS + "s rồi tự gửi lại, không tính lần thử");
                });
                return;
            }
        }
        sr.retryOrFail(refId, max, msg);
    }
    /** Lỗi mạng: NOT_SENT = yêu cầu chưa tới máy chủ (an toàn gửi lại); MAYBE_SENT = đứt giữa chừng (có thể đã tạo); NONE = không phải lỗi mạng. */
    static ScriptImageRunner.Network network(Throwable e) {
        if (ark.service.access.SubmitUncertain.notSent(e)) return ScriptImageRunner.Network.NOT_SENT;
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (m.contains("goaway") || m.contains("connection reset") || m.contains("broken pipe") || t instanceof java.io.EOFException
                    || t instanceof java.net.SocketException || t instanceof java.net.http.HttpTimeoutException)
                return ScriptImageRunner.Network.MAYBE_SENT;
        }
        return ScriptImageRunner.Network.NONE;
    }
    /** Bộ lọc an toàn của model chặn prompt (OpenAI "may violate our guardrails" / "safety system"): không ổn định, thử lại thường qua. */
    static boolean guardrail(ark.integration.api888.Api888Exception e) {
        if (e.status() != 400 && e.status() != 422) return false;
        String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
        return m.contains("guardrail") || m.contains("safety system") || m.contains("content policy") || m.contains("moderation");
    }
}
