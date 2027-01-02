package ark.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import ark.config.Config;
import ark.service.api888.Api888Accounts;
import ark.service.api888.Api888Pool;
import ark.entity.GeneratedFile;
import ark.integration.api888.Api888Client;
import ark.integration.byteplus.Json;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Task ảnh bất đồng bộ 888API: gửi (Idempotency-Key, chờ 429), tìm lại task theo khoá, theo dõi tiếp task đã gửi, chờ kết quả.
 * Tách từ Api888Service.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class Api888ImageTasks {
    private final Api888Service sr;

    Api888ImageTasks(Api888Service sr) {
        this.sr = sr;
    }

    /**
     * Lần trước đã gửi ảnh này (cùng vân tay) mà chưa lấy được kết quả: theo dõi tiếp task cũ trên đúng tài khoản, hoặc tìm
     * task theo khoá đã gửi. true = đã lưu ảnh xong; false = không có gì để theo dõi → gửi mới.
     */
    boolean resumeImage(ImageJobMemo memo, String fp, String what, Path target, Consumer<String> say)
            throws IOException, InterruptedException {
        String task = memo.payload("888-task", fp);
        String sentKey = task == null ? memo.payload("888-key", fp) : null;
        String data = task != null ? task : sentKey;
        if (data == null || !data.contains("|")) return false;
        String acct = data.substring(0, data.indexOf('|'));
        String value = data.substring(data.indexOf('|') + 1);
        try (Api888Pool.Lease lease = sr.pool.attach(Api888Pool.Kind.IMAGE, acct)) {
            Api888Client c = lease.client();
            String tag = what + " · " + lease.name();
            if (task == null) {
                Map<String, Object> found = findByKey(c, value, say);
                String id = found == null ? null : Api888Client.taskId(found);
                if (id == null) { // 888API chưa nhận lần gửi đó → gửi mới
                    memo.forget();
                    return false;
                }
                task = id;
                memo.remember("888-task", fp, acct + "|" + task);
            } else {
                task = value;
            }
            say.accept(tag + " – theo dõi tiếp task đã gửi " + task + " (không gửi lại, không tính tiền 2 lần)…");
            log.info("888API ảnh: theo dõi tiếp task {} ({})", task, tag);
            Map<String, Object> res = waitTaskRemembered(c, task, tag, say, memo);
            say.accept("888API đã tạo xong – đang tải ảnh về…");
            c.saveImage(res, target);
            memo.forget();
            return true;
        }
    }
    /** waitTask; task hỏng / hết hạn hẳn thì quên task (lần sau được gửi mới), lỗi mạng thì giữ để theo dõi tiếp. */
    static Map<String, Object> waitTaskRemembered(Api888Client c, String task, String what, Consumer<String> say, ImageJobMemo memo)
            throws IOException, InterruptedException {
        try {
            return waitTask(c, task, what, say);
        } catch (ark.integration.api888.Api888Exception e) {
            if (e.status() == 422 || Api888Service.TASK_EXPIRED.equals(e.code()) || e.status() == 404) memo.forget();
            throw e;
        }
    }
    /** Gửi task (giãn cách và chờ 429 theo từng tài khoản). null = máy chủ chưa có /v1/images/tasks. */
    Map<String, Object> submitTask(Api888Pool.Lease lease, Api888Client c, String id, String prompt, String size, List<Path> send,
                                           Map<String, Object> body, String what, Consumer<String> say, ImageJobMemo memo, String fp)
            throws IOException, InterruptedException {
        Instant giveUp = Instant.now().plus(Duration.ofMinutes(Api888Service.BUSY_GIVE_UP_MINUTES));
        int streak = 0;
        for (int attempt = 0; ; attempt++) {
            long wait;
            while ((wait = sr.pool.busyMillis(lease)) > 0) {
                say.accept(what + " – tài khoản 888API đang bận (429), chờ " + (wait + 999) / 1000 + "s rồi gửi…");
                Thread.sleep(Math.min(wait, 5000));
            }
            sr.pool.gap(lease);
            say.accept(what + " – đang gửi…");
            String key = UUID.randomUUID().toString().replace("-", ""); // mỗi lần gửi một khoá mới (429 = máy chủ chưa nhận)
            memo.remember("888-key", fp, lease.accountId() + "|" + key); // mất phản hồi → lần thử sau tìm lại task theo khoá này
            try {
                return send.isEmpty() ? c.submitImageTask(key, body) : c.submitImageEditTask(key, id, prompt, size, send);
            } catch (ark.integration.api888.Api888Exception e) {
                if (e.status() == 429) {
                    int n = ++streak;
                    long secs = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : Math.min(300, 15L << Math.min(n - 1, 4));
                    sr.pool.busy(lease, secs + (long) (Math.random() * 5));
                    log.info("888API ảnh ({}): 429 ({}) – tài khoản này chờ {}s", lease.name(), e.getMessage(), secs);
                    if (Instant.now().isAfter(giveUp)) throw e;
                    continue;
                }
                if ((e.status() == 404 || e.status() == 405) && attempt == 0) return null;
                if (e.status() >= 500 || !e.refused()) {
                    Map<String, Object> found = findByKey(c, key, say);
                    if (found != null) return found;
                }
                throw e;
            } catch (IOException e) { // đứt / hết giờ lúc gửi: có thể 888API đã nhận → tìm theo khoá, không gửi lại
                Map<String, Object> found = findByKey(c, key, say);
                if (found != null) return found;
                throw e;
            }
        }
    }
    /** null = 888API trả lời rõ là chưa nhận; không hỏi được (mạng / 5xx) thì ném lỗi, không coi là chưa nhận. */
    static Map<String, Object> findByKey(Api888Client c, String key, Consumer<String> say) throws IOException, InterruptedException {
        say.accept("888API: mất phản hồi lúc gửi – đang kiểm tra 888API đã nhận ảnh chưa…");
        IOException last = null;
        for (long w : new long[] {5000, 15000, 30000}) {
            Thread.sleep(w);
            last = null;
            try {
                Map<String, Object> r = c.imageTaskByKey(key);
                if (Api888Client.taskId(r) != null) return r;
            } catch (ark.integration.api888.Api888Exception e) {
                if (e.status() != 404) last = e;
            } catch (IOException e) {
                last = e;
            }
        }
        if (last != null) throw new IOException("Chưa hỏi được 888API đã nhận ảnh chưa: " + last.getMessage(), last);
        return null;
    }
    /** Hỏi tiến độ task tới khi xong; trả JSON kết quả ({data:[{url}]}). */
    static Map<String, Object> waitTask(Api888Client c, String task, String what, Consumer<String> say)
            throws IOException, InterruptedException {
        return waitTask(c, task, what, say, 8000, 4000);
    }
    static Map<String, Object> waitTask(Api888Client c, String task, String what, Consumer<String> say, long pollMs, long jitterMs)
            throws IOException, InterruptedException {
        Instant start = Instant.now();
        Instant deadline = start.plus(Duration.ofMinutes(Api888Service.TASK_MAX_MINUTES));
        int errors = 0;
        String shortId = task.length() > 8 ? task.substring(0, 8) : task;
        while (true) {
            Thread.sleep(pollMs + (long) (Math.random() * jitterMs));
            long sec = Duration.between(start, Instant.now()).toSeconds();
            String clock = sec / 60 + ":" + String.format("%02d", sec % 60);
            Map<String, Object> st;
            try {
                st = c.imageTask(task);
                errors = 0;
            } catch (ark.integration.api888.Api888Exception e) {
                if (e.status() == 429) {
                    Thread.sleep(1000L * (e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 20));
                    continue;
                }
                if ((e.status() == 404 || e.status() >= 500) && ++errors <= 20) continue;
                throw e;
            } catch (IOException e) {
                if (++errors <= 20) continue;
                throw e;
            }
            String status = String.valueOf(Json.str(st, "status")).toLowerCase(java.util.Locale.ROOT);
            switch (status) {
                case "success", "succeeded", "completed" -> {
                    return taskResult(c, task, pollMs);
                }
                case "failed" -> {
                    Map<String, Object> r = taskResult(c, task, pollMs); // thất bại: /result trả mã lỗi gốc → ném Api888Exception
                    if (!Json.list(r, "data").isEmpty()) return r;
                    throw new ark.integration.api888.Api888Exception(422, "task_failed", "888API tạo ảnh thất bại: " + Json.write(r), null);
                }
                case "expired", "interrupted" -> throw new ark.integration.api888.Api888Exception(503, Api888Service.TASK_EXPIRED,
                        "888API xếp hàng quá lâu, task bị huỷ trước khi chạy (chưa tạo ảnh)", null);
                case "unknown" -> throw new ark.integration.api888.Api888Exception(502, "task_unknown",
                        "888API chưa xác nhận kết quả task " + task + " – kiểm tra lịch sử 888API trước khi tạo lại", null);
                default -> say.accept(what + " – " + ("running".equals(status) ? "đang tạo ảnh" : "đang xếp hàng ở 888API")
                        + " · " + clock + " · task " + shortId);
            }
            if (Instant.now().isAfter(deadline)) {
                throw new IOException("888API quá " + Api888Service.TASK_MAX_MINUTES + " phút chưa xong task " + task + " (trạng thái " + status + ")");
            }
        }
    }
    static Map<String, Object> taskResult(Api888Client c, String task, long pollMs) throws IOException, InterruptedException {
        for (int i = 0; ; i++) {
            try {
                return c.imageTaskResult(task);
            } catch (ark.integration.api888.Api888Exception e) {
                // 409 = gọi sớm; task "failed" thì /result trả đúng mã lỗi gốc (có thể 5xx) → sau vài lần ném nguyên lỗi
                boolean again = e.status() == 409 || e.status() == 429 || e.status() >= 500;
                if (!again || i >= 4) throw e;
            } catch (IOException e) {
                if (i >= 4) throw e;
            }
            Thread.sleep(Math.min(5000, pollMs));
        }
    }
}
