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
 * Chạy clip bằng 888API: gửi task (đổi link ảnh khi 888API không tải được), theo dõi, phân loại lỗi riêng của 888API.
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ClipRunnerApi888 {
    private final ScriptRunner sr;

    ClipRunnerApi888(ScriptRunner sr) {
        this.sr = sr;
    }

    /** 888API không lấy được trạng thái task từ dịch vụ tạo video (HTTP 400 fail_to_fetch_task). */
    static boolean isFetchFail(ark.integration.api888.Api888Exception e) {
        String c = e.code() == null ? "" : e.code();
        return c.equalsIgnoreCase("fail_to_fetch_task") || String.valueOf(e.getMessage()).contains("fail_to_fetch_task");
    }
    /** Lỗi "không đọc được ảnh tham chiếu" (REFERENCE_UNREADABLE / reference_prepare_failed): task chưa được tạo. */
    static boolean refUnreadable(ark.integration.api888.Api888Exception e) {
        String s = (e.code() + " " + e.getMessage()).toUpperCase(Locale.ROOT);
        return s.contains("REFERENCE_UNREADABLE") || s.contains("REFERENCE_PREPARE_FAILED");
    }
    /** 5xx mà mã lỗi nói rõ chưa tạo task (888API bận đọc ảnh, không đọc được ảnh, model đã gỡ): gửi lại được. */
    static boolean notCreated(ark.integration.api888.Api888Exception e) {
        String s = (e.code() + " " + e.getMessage()).toUpperCase(Locale.ROOT);
        return refUnreadable(e) || s.contains("RELAY_BUSY") || s.contains("RELAY_UNAVAILABLE") || s.contains("MODEL_RETIRED") || s.contains("MODEL_NOT_FOUND");
    }
    /** Ảnh thứ mấy bị lỗi (1-based), theo "第 4 份参考图片" / "image 4" / "reference 4"; null nếu không rõ. */
    static Integer refIndex(String msg) {
        if (msg == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("第\\s*(\\d+)\\s*(?:份|张|个)").matcher(msg);
        if (m.find()) return Integer.parseInt(m.group(1));
        m = java.util.regex.Pattern.compile("(?i)(?:image|reference|ref)\\s*#?\\s*(\\d+)").matcher(msg);
        return m.find() ? Integer.parseInt(m.group(1)) : null;
    }
    /**
     * Clip 888API: lấy một luồng của tài khoản 888API còn trống ({@link ark.service.api888.Api888Pool}), gửi task, giữ luồng tới khi
     * tải xong video. Tài khoản hết tiền / key sai lúc gửi (chưa tạo task) → tài khoản nghỉ, gửi lại bằng tài khoản khác. taskId lưu
     * kèm tài khoản ({@code 888:a<tk>:<task>}) để lần sau hỏi tiến độ / tải về bằng đúng key đã gửi.
     */
    void runApi888(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        Api888Service.Model m = Api888Service.model(project.getApi888Model());
        ark.service.api888.Api888Pool.Lease lease = null;
        try {
            String taskId;
            boolean fresh = clip.getTaskId() == null;
            if (fresh) {
                while (true) {
                    lease = sr.api888Pool.acquire(ark.service.api888.Api888Pool.Kind.VIDEO, say, "888API " + m.id());
                    try {
                        taskId = submitApi888Relinking(lease, clip, project, m, say);
                        break;
                    } catch (ark.integration.api888.Api888Exception e) {
                        ark.service.api888.Api888Pool.Lease failed = lease;
                        lease = null;
                        failed.release();
                        if (sr.api888Pool.failed(failed, e) && sr.api888Pool.hasOtherActive(failed.accountId())) {
                            say.accept("888API: tài khoản " + failed.name() + " hết tiền / lỗi key (chưa tạo task) – gửi bằng tài khoản khác…");
                            continue;
                        }
                        throw e;
                    }
                }
                log.info("Clip {} ({}): gửi task 888API {} model {} bằng tài khoản {}", clipId, clip.getCode(), taskId, m.id(), lease.name());
            } else {
                String[] ref = parseApi888TaskRef(clip.getTaskId());
                taskId = ref[1];
                lease = sr.api888Pool.attach(ark.service.api888.Api888Pool.Kind.VIDEO, ref[0]);
                say.accept("Theo dõi tiếp task 888API " + taskId + " (tài khoản " + lease.name() + ")");
            }
            followApi888(clip, project, m, taskId, lease.client(), fresh, say);
        } finally {
            if (lease != null) lease.release();
        }
    }
    /**
     * Tải video của task đã xong. Link trong phản hồi hỏng / hết hạn (4xx, link không hợp lệ) → lấy qua /v1/videos/{id}/content.
     * Vẫn lỗi → IOException thường: ClipErrorPolicy coi là lỗi tạm thời, GIỮ taskId để lần sau chỉ tải lại, không gửi task mới
     * (task đã tính tiền). Trước đây link tương đối ném IllegalArgumentException → clip lỗi hẳn và mất taskId (25/12/2026).
     */
    static void downloadDone(ark.integration.api888.Api888Client client, String taskId, String url, Path target)
            throws IOException, InterruptedException {
        try {
            try {
                client.download(taskId, url, target);
            } catch (ark.integration.api888.Api888Exception e) {
                boolean linkBad = e.status() == 0 || (e.status() >= 400 && e.status() < 500);
                if (url == null || !linkBad) throw e;
                client.download(taskId, null, target);
            }
        } catch (ark.integration.api888.Api888Exception | RuntimeException e) {
            throw new IOException("888API đã tạo xong video (task " + taskId + ") nhưng tải về lỗi: " + e.getMessage(), e);
        }
    }
    /** taskId lưu trong clip: {@code 888:a<tài khoản>:<task>}. */
    static String api888TaskRef(String accountId, String taskId) {
        return ScriptRunner.API888_PREFIX + "a" + accountId + ":" + taskId;
    }
    /** [tài khoản (null với clip bản cũ), task] từ taskId đã lưu. */
    static String[] parseApi888TaskRef(String stored) {
        String rest = stored.substring(ScriptRunner.API888_PREFIX.length());
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("^a(\\d+):(.+)$").matcher(rest);
        return mm.matches() ? new String[] {mm.group(1), mm.group(2)} : new String[] {null, rest};
    }
    /** Hỏi tiến độ task 888API tới khi xong rồi tải video về dự án. */
    void followApi888(ScriptClip clip, ScriptProject project, Api888Service.Model m, String taskId,
                              ark.integration.api888.Api888Client client, boolean fresh, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        // Task vừa gửi: chờ một nhịp rồi mới hỏi tiến độ – hỏi ngay thì 888API hay trả fail_to_fetch_task (chưa lấy được task)
        long nextPoll = fresh ? System.currentTimeMillis() + ScriptRunner.API888_POLL_MS : 0;
        int netErrors = 0;
        int notFound = 0;
        int fetchFails = 0;
        String url = null;
        while (true) {
            if (sr.halted(clipId)) {
                sr.throwIfStopped(clipId);
                sr.finish(clipId, ScriptClip.Status.CANCELLED,
                        "Đã dừng theo dõi – 888API không có lệnh huỷ nên task " + taskId + " vẫn chạy trên 888API", false);
                return;
            }
            if (System.currentTimeMillis() >= nextPoll) {
                Map<String, Object> t;
                try {
                    t = client.task(taskId);
                    netErrors = 0;
                    notFound = 0;   // đếm "liền": hỏi được thì về 0 (task xếp hàng lâu, lỗi lẻ tẻ không cộng dồn thành mất lượt)
                    fetchFails = 0;
                } catch (ark.integration.api888.Api888Exception e) {
                    // Tài liệu: một lần 404 chưa chắc task mất → xem lại vài lần
                    if ((e.status() == 404 || e.status() == 410) && ++notFound < 5) {
                        say.accept("888API chưa thấy task (" + e.status() + "), xem lại sau 30s…");
                        nextPoll = System.currentTimeMillis() + 30_000;
                        continue;
                    }
                    // fail_to_fetch_task khi XEM tiến độ: 888API chưa lấy được trạng thái từ dịch vụ tạo video – task vẫn có thể
                    // đang chạy (đã tính tiền) → xem lại cùng task, không gửi task mới
                    if (isFetchFail(e) && ++fetchFails <= ScriptRunner.API888_FETCH_RETRIES) {
                        say.accept("888API chưa lấy được trạng thái task (fail_to_fetch_task, lần " + fetchFails + "/"
                                + ScriptRunner.API888_FETCH_RETRIES + "), xem lại sau 30s…");
                        nextPoll = System.currentTimeMillis() + 30_000;
                        continue;
                    }
                    if (isFetchFail(e)) {
                        log.warn("Clip {} ({}): task 888API {} – {} lần liền fail_to_fetch_task", clipId, clip.getCode(), taskId, fetchFails - 1);
                    }
                    if (e.status() != 429 && e.status() < 500) throw e;
                    int wait = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 30;
                    say.accept("888API bận (" + e.status() + "), xem lại tiến độ sau " + wait + "s");
                    nextPoll = System.currentTimeMillis() + wait * 1000L;
                    continue;
                } catch (IOException e) {
                    if (++netErrors > 30) throw e;
                    say.accept("Lỗi mạng khi xem tiến độ (" + netErrors + "), thử lại sau 20s…");
                    nextPoll = System.currentTimeMillis() + 20_000;
                    continue;
                }
                Object task = Json.str(t, "status") == null && Json.path(t, "data") instanceof Map ? Json.path(t, "data") : t;
                String status = String.valueOf(Json.str(task, "status")).toLowerCase(Locale.ROOT);
                if (status.equals("failed") || status.equals("failure") || status.equals("error") || status.equals("cancelled")) {
                    String why = api888Error(task);
                    Integer limit = promptLimit(why);
                    if (limit != null) {
                        ScriptRunner.API888_PROMPT_LIMITS.put(m.id(), limit);
                        throw new ScriptRunner.TaskFailed("PromptTooLong", promptTooLong(clip.getPrompt().length(), limit, m.id()));
                    }
                    throw new ScriptRunner.TaskFailed(Api888Outage.unstable(why) ? "Api888Unstable" : "Api888Failed",
                            "888API báo lỗi: " + api888Vietnamese(why)
                                    + ("refunded".equalsIgnoreCase(Json.str(task, "billing_status")) ? " (đã hoàn tiền)" : ""));
                }
                if (status.equals("completed") || status.equals("succeeded") || status.equals("success")) {
                    url = Json.str(task, "url");
                    if (url == null) url = Json.str(task, "video_url");
                    if (url == null) url = Json.str(task, "content", "video_url");
                    break;
                }
                Object pct = Json.path(task, "progress");
                say.accept("888API: " + (status.equals("queued") ? "đang xếp hàng" : status.equals("in_progress") ? "đang tạo" : status)
                        + (pct != null ? " (" + pct + "%)" : ""));
                nextPoll = System.currentTimeMillis() + ScriptRunner.API888_POLL_MS;
            }
            Thread.sleep(1000);
        }

        saveDone(clip, project, m.id(), taskId, client, url, say);
    }
    /** Tải video task đã xong về thư mục dự án, ghi vào Thư viện, clip → Thành công. Dùng chung cho Api888DownloadRescue. */
    void saveDone(ScriptClip clip, ScriptProject project, String modelId, String taskId, ark.integration.api888.Api888Client client,
                  String url, Consumer<String> say) throws IOException, InterruptedException {
        Long clipId = clip.getId();
        Path target = sr.freeTarget(project, clip, "mp4");
        say.accept("Đang tải video từ 888API…");
        downloadDone(client, taskId, url, target);
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "888-" + modelId, clip.getPrompt(),
                ScriptRunner.API888_PREFIX + taskId);
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
        sr.api888Outage.succeeded(project.getId(), modelId, clipId);
    }
    /** "Your prompt cannot exceed 5000 characters." → 5000; không phải lỗi độ dài prompt → null. */
    static Integer promptLimit(String error) {
        if (error == null) return null;
        java.util.regex.Matcher x = ScriptRunner.PROMPT_LIMIT.matcher(error);
        return x.find() ? Integer.valueOf(x.group(1)) : null;
    }
    static String promptTooLong(int length, int limit, String model) {
        return "Prompt quá dài: " + length + " ký tự, model " + model + " trên 888API chỉ nhận tối đa " + limit
                + " ký tự (chưa tạo video, không tốn tiền). Bấm Chi tiết rút gọn prompt clip này, hoặc đổi model trong Cấu hình chạy"
                + " (vd seedance2.0-933-c5-fast nhận 8000 ký tự) rồi bấm Tạo lại.";
    }
    /** Gộp khoảng trắng thừa (dấu cách liền nhau, dòng trống liên tiếp) – không đổi chữ nào của prompt. */
    static String compactPrompt(String p) {
        if (p == null) return null;
        String s = p.replace("\r\n", "\n").replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" ?\n ?", "\n").replaceAll("\n{3,}", "\n\n");
        return s.strip();
    }
    /** Dịch câu lỗi tiếng Trung hay gặp của 888API; câu lạ giữ nguyên. */
    static String api888Vietnamese(String why) {
        return why.replace("生成服务暂时不稳定，请先查看任务状态，避免重复提交。", "dịch vụ tạo video của 888API đang trục trặc")
                .replace("本次生成未完成，暂时无法确定具体原因。请保留任务号，以便查询。", "888API không tạo xong video và không nói rõ lý do");
    }
    static String api888Error(Object task) {
        Object err = Json.path(task, "error");
        String msg = err instanceof Map ? Json.str(err, "message") : err instanceof String s ? s : null;
        String code = err instanceof Map ? Json.str(err, "code") : null;
        if (msg == null) msg = Json.str(task, "message");
        if (msg == null) msg = Json.str(task, "fail_reason");
        if (msg == null) msg = "task failed";
        return code != null && !msg.contains(code) ? code + " – " + msg : msg;
    }
    /**
     * Gửi task; 888API không đọc được link ảnh (REFERENCE_UNREADABLE – chưa tạo task, không tốn tiền) → bỏ link cũ, tải ảnh
     * đó lên lại lấy link mới, chờ rồi gửi lại (tài liệu: không thử lại liên tục cùng một link). Hết lượt → lỗi rõ ảnh nào.
     */
    String submitApi888Relinking(ark.service.api888.Api888Pool.Lease lease, ScriptClip clip, ScriptProject project,
                                         Api888Service.Model m, Consumer<String> say) throws Exception {
        List<String> codes = clip.refList();
        for (int round = 0; ; round++) {
            Map<String, Object> body = api888Payload(clip, project, m, say);
            say.accept("Đang gửi task lên 888API (" + m.id() + ", " + body.get("duration") + "s)…");
            try {
                return parseApi888TaskRef(sr.send(clip.getId(), "888API · " + m.id(),
                        () -> api888TaskRef(lease.accountId(), submitApi888(lease.client(), body))))[1];
            } catch (ark.integration.api888.Api888Exception e) {
                if (!refUnreadable(e)) throw e;
                Integer idx = refIndex(e.getMessage());
                String which = idx != null && idx >= 1 && idx <= codes.size() ? "ảnh " + idx + " (mã " + codes.get(idx - 1) + ")" : "ảnh tham chiếu";
                if (round >= ScriptRunner.API888_REF_RELINKS) {
                    String host = "LITTERBOX".equals(sr.api888.imageHost())
                            ? "Litterbox đang chậm / bị chặn với máy chủ 888API – nên bật TOS (console.byteplus.com → Object Storage) rồi chọn “Nơi để ảnh: TOS” ở Cài đặt › 888API"
                            : "kiểm tra ảnh còn mở được không, giảm số luồng song song, hoặc thử “Nơi để ảnh: Litterbox” ở Cài đặt › 888API";
                    throw new ScriptRunner.Api888RefUnreadable("888API không đọc được " + which + " dù đã đổi link mới " + ScriptRunner.API888_REF_RELINKS
                            + " lần (chưa tạo task, không tốn tiền) – " + host + ", rồi bấm Chạy lại. Chi tiết: " + e.getMessage());
                }
                // bỏ link cũ: ảnh được chỉ rõ, không rõ thì cả các ảnh của clip
                Map<String, ScriptReference> refs = sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                        .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
                List<String> stale = idx != null && idx >= 1 && idx <= codes.size() ? List.of(codes.get(idx - 1)) : codes;
                for (String c : stale) {
                    ScriptReference r = refs.get(c);
                    if (r != null && r.getFileId() != null) sr.api888.forgetUrl(r.getFileId(), project.getFolder());
                }
                int wait = 15 * (round + 1);
                say.accept("888API không đọc được " + which + " – tải ảnh lên lại lấy link mới, gửi lại sau " + wait + "s (lần " + (round + 1)
                        + "/" + ScriptRunner.API888_REF_RELINKS + ")");
                Thread.sleep(wait * 1000L);
            }
        }
    }
    /**
     * Link HTTPS công khai của ảnh tham chiếu theo đúng thứ tự clip (Ảnh 1, 2…): ảnh trong thư viện dự án được tải lên chỗ để
     * ảnh tạm (Cài đặt › 888API: TOS / Litterbox), mỗi ảnh một lần. Dùng cho 888API và 1Route (chỉ nhận link ảnh).
     */
    List<String> publicRefUrls(ScriptClip clip, ScriptProject project, String who, boolean pngJpegOnly, Consumer<String> say)
            throws Exception {
        List<String> codes = clip.refList();
        Map<String, ScriptReference> refs = sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<String> images = new ArrayList<>();
        for (String code : codes) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = sr.fileLibrary.get(r.getFileId());
            Path path = sr.fileLibrary.pathOf(f);
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy");
            }
            if (Files.size(path) > ScriptRunner.MAX_IMAGE_BYTES) throw new IllegalArgumentException("Ảnh " + f.getName() + " của mã " + code + " > 30 MB");
            if (pngJpegOnly) {
                String mime = ScriptRunner.imageMime(Files.readAllBytes(path), f.getName());
                if (!"image/png".equals(mime) && !"image/jpeg".equals(mime)) {
                    throw new IllegalArgumentException(who + " chỉ nhận ảnh PNG/JPEG – ảnh " + f.getName() + " của mã " + code + " không phải");
                }
            }
            try {
                images.add(sr.api888.imageUrl(f, project.getFolder(), msg -> say.accept(code + ": " + msg)));
            } catch (IllegalStateException e) {
                String why = e.getMessage() == null ? "" : e.getMessage();
                if (why.contains("TOS") && !why.contains("Litterbox")) {
                    why += " – hoặc đổi “Nơi để ảnh” sang Litterbox ở Cài đặt › 888API (link công khai, tự xoá sau 72 giờ)";
                }
                throw new IllegalStateException("Không tạo được link ảnh " + code + " cho " + who + ": " + why, e);
            }
        }
        return images;
    }
    /** Body POST /v1/videos: ảnh tham chiếu theo đúng thứ tự clip (Ảnh 1, 2…), là link HTTPS của ảnh trong dự án. */
    Map<String, Object> api888Payload(ScriptClip clip, ScriptProject project, Api888Service.Model m, Consumer<String> say)
            throws Exception {
        String prompt = clip.getPrompt();
        int limit = ScriptRunner.API888_PROMPT_LIMITS.getOrDefault(m.id(), m.promptMax());
        if (limit > 0 && prompt.length() > limit) {
            String compact = compactPrompt(prompt);
            if (compact.length() > limit) throw new IllegalArgumentException(promptTooLong(prompt.length(), limit, m.id()));
            say.accept("Prompt " + prompt.length() + " ký tự > " + limit + " – đã gộp khoảng trắng thừa còn " + compact.length() + " ký tự");
            prompt = compact;
        }
        List<String> codes = clip.refList();
        if (codes.size() > m.maxImages()) {
            throw new IllegalArgumentException(m.id() + " chỉ nhận tối đa " + m.maxImages() + " ảnh, clip có " + codes.size()
                    + " ảnh – đổi model 888API trong Cấu hình chạy");
        }
        List<String> images = publicRefUrls(clip, project, "888API", m.id().endsWith("-face"), say);
        int seconds = Api888Service.seconds(m, clip.getDuration());
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("model", m.id());
        body.put("prompt", prompt);
        body.put("duration", seconds);
        body.put("seconds", seconds); // có model bắt buộc seconds; gửi cả hai cùng giá trị là hợp lệ
        body.put("ratio", project.getRatio());
        body.put("resolution", m.resolution());
        if (!images.isEmpty()) body.put(m.imageField(), images);
        return body;
    }
    /**
     * Gửi task 888API. Tài liệu: không tự gửi lại khi hết giờ / mất kết nối sau khi đã gửi (task có thể đã được tạo).
     * Không kết nối được (chưa gửi) → lỗi mạng thường, thử lại an toàn; còn lại → tạm dừng dự án cho người dùng kiểm tra.
     */
    String submitApi888(ark.integration.api888.Api888Client client, Map<String, Object> body) throws Exception {
        Map<String, Object> r;
        try {
            r = client.create(body);
        } catch (ark.integration.api888.Api888Exception e) {
            if (isFetchFail(e)) {
                // 888API từ chối TẠO task (không trả mã task → chưa tạo video, không tốn tiền). Gặp ở các model Seedance 2.5
                // (seedance2.5-flash-720p, sd2.5-720p-full) trong khi 2.0 chạy bình thường; gửi lại ngay vẫn bị → báo lỗi luôn
                throw new ScriptRunner.Api888SubmitRejected("888API không tạo được task với model " + body.get("model")
                        + " (fail_to_fetch_task – dịch vụ tạo video phía 888API lỗi, không nói lý do; chưa tạo video, không tốn tiền)."
                        + " Đổi model 888API khác (vd Seedance 2.0) trong Cấu hình chạy rồi bấm Tạo lại, hoặc gửi request id cho 888API: "
                        + e.getMessage());
            }
            if (e.status() >= 500 && !notCreated(e)) {
                throw SubmitUncertain.of("888API", "Nhật ký trên 888api.xin/console", e);
            }
            throw e;
        } catch (java.net.ConnectException | java.nio.channels.UnresolvedAddressException e) {
            throw new IOException("Không kết nối được 888API: " + GlobalExceptionHandler.describe(e), e);
        } catch (IOException e) {
            throw SubmitUncertain.of("888API", "Nhật ký trên 888api.xin/console", e);
        }
        String id = ark.integration.api888.Api888Client.taskId(r);
        if (id == null) throw SubmitUncertain.of("888API", "Nhật ký trên 888api.xin/console", "trả lời không có mã task");
        return id;
    }
}
