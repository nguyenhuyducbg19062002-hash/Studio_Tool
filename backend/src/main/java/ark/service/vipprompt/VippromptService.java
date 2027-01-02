package ark.service.vipprompt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.integration.byteplus.Json;
import ark.integration.vipprompt.VippromptClient;
import ark.integration.vipprompt.VippromptException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Vipprompt / 狼帧 (vipprompt.cn) – nguồn video thứ sáu (Seedance 2.0 / 2.5 / 2.6, HappyWan, Kling, MiniMax, Pixverse, Magi…)
 * và ảnh tham chiếu (GPT Image / Nano Banana). Một API key dùng chung. Model + giá đọc từ danh mục công khai
 * ({@link VippromptCatalog}). Ảnh trên máy tải lên /v1/reference-media (link giữ 24 giờ) – không cần TOS / Litterbox.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VippromptService {
    /** Mã task trên clip / ảnh: "vp:" + mã X-LF-Task-ID app tự tạo. */
    public static final String TASK_PREFIX = "vp:";
    public static final String DEFAULT_VIDEO_MODEL = "Lz-sd-2.5-官KEY";
    /** Mỗi tài khoản chỉ tải lên tối đa 2 file cùng lúc (tài liệu mục 7). */
    static final Semaphore UPLOAD_GATE = new Semaphore(2, true);
    /** Link ảnh đã tải lên còn dùng lại được trong 20 giờ (Vipprompt giữ 24 giờ). */
    private static final Duration UPLOAD_REUSE = Duration.ofHours(20);

    private final Config config;
    /** Địa chỉ API (test đổi sang máy chủ giả). */
    String baseUrl = VippromptClient.BASE;

    private record Uploaded(String url, Instant at) {}

    /** sha256 nội dung file → link đã tải lên (tránh tải 1 ảnh nhân vật lên lại cho mỗi clip). */
    private final Map<String, Uploaded> uploads = new ConcurrentHashMap<>();
    private final Map<String, VippromptClient> clients = new ConcurrentHashMap<>();

    public boolean configured() {
        return !config.vippromptKey().isEmpty();
    }

    public VippromptClient client() {
        if (!configured()) throw new IllegalStateException("Chưa nhập API key Vipprompt – vào Tài khoản Seedance › Vipprompt");
        String key = config.vippromptKey();
        return clients.computeIfAbsent(baseUrl + "|" + key, k -> new VippromptClient(baseUrl, key));
    }

    /** Lưu key (trống / dạng che "…" = giữ key cũ). */
    public void save(String key) throws IOException {
        if (key != null && !key.isBlank() && !key.contains("…")) config.setVippromptKey(key.trim());
        config.save();
    }

    public void clear() throws IOException {
        config.setVippromptKey("");
        config.save();
    }

    /** Trạng thái key (kiểm bằng GET /v1/models: model nào key được dùng) + danh mục model video. */
    public Map<String, Object> status(boolean check) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", mask(config.vippromptKey()));
        m.put("keySet", configured());
        if (check && configured()) {
            try {
                List<String> ids = new ArrayList<>();
                for (Object x : Json.list(client().models(), "data")) {
                    String id = Json.str(x, "id");
                    if (id != null) ids.add(id);
                }
                m.put("allowed", ids);
                m.put("ok", true);
            } catch (Exception e) {
                m.put("ok", false);
                m.put("error", e.getMessage());
            }
        }
        if (check) VippromptCatalog.load(true);
        List<Map<String, Object>> vm = new ArrayList<>();
        for (VippromptCatalog.VideoModel v : VippromptCatalog.videoModels()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", v.id());
            x.put("group", v.group());
            x.put("billing", v.billing());
            x.put("resolutions", v.resolutions());
            x.put("durations", v.durations());
            x.put("min", v.durations().isEmpty() ? null : v.durations().get(0));
            x.put("max", v.durations().isEmpty() ? null : v.durations().get(v.durations().size() - 1));
            x.put("ratios", v.ratios());
            x.put("maxImages", v.maxImages());
            x.put("modes", v.modes());
            x.put("price", v.price());
            x.put("desc", v.desc());
            vm.add(x);
        }
        m.put("models", vm);
        if (VippromptCatalog.lastError() != null) m.put("catalogError", VippromptCatalog.lastError());
        return m;
    }

    private static String mask(String k) {
        if (k == null || k.isEmpty()) return "";
        return k.length() < 10 ? "…" : k.substring(0, 5) + "…" + k.substring(k.length() - 4);
    }

    // ---------- tải ảnh tham chiếu ----------

    /**
     * Tải ảnh trên máy lên Vipprompt, trả link. Ảnh lớn được thu nhỏ JPEG ≤ 2048 px (như 888API) – giới hạn của Vipprompt là 20 MiB.
     * Cùng nội dung tải trong 20 giờ qua thì dùng lại link cũ.
     */
    public String uploadImage(Path file, Consumer<String> say) throws IOException, InterruptedException {
        Path small = ark.service.Api888Service.uploadCopy(file);
        try {
            String sha = sha256(small);
            Uploaded u = uploads.get(sha);
            if (u != null && u.at().plus(UPLOAD_REUSE).isAfter(Instant.now())) return u.url();
            VippromptClient c = client();
            for (int attempt = 1; ; attempt++) {
                UPLOAD_GATE.acquire();
                try {
                    say.accept("Đang tải ảnh " + file.getFileName() + " lên Vipprompt…");
                    String url = c.uploadReference(small, "image");
                    uploads.put(sha, new Uploaded(url, Instant.now()));
                    return url;
                } catch (VippromptException e) {
                    if ((e.status() == 429 || e.status() >= 500) && attempt < 6) {
                        int wait = e.retryAfterSeconds() != null ? Math.max(3, e.retryAfterSeconds()) : 5 * attempt;
                        say.accept("Vipprompt bận khi tải ảnh (" + e.status() + "), thử lại sau " + wait + "s…");
                        Thread.sleep(wait * 1000L);
                        continue;
                    }
                    throw e;
                } catch (IOException e) {
                    if (attempt >= 4) throw e;
                    Thread.sleep(3000L * attempt);
                } finally {
                    UPLOAD_GATE.release();
                }
            }
        } finally {
            if (!small.equals(file)) Files.deleteIfExists(small);
        }
    }

    private static String sha256(Path p) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    // ---------- video ----------

    /** Số giây gửi cho clip dài {@code clip} giây: mức nhỏ nhất ≥ clip, dài hơn mức lớn nhất thì cắt về mức lớn nhất. */
    public static int seconds(VippromptCatalog.VideoModel m, int clip) {
        if (m.durations().isEmpty()) return clip;
        for (int d : m.durations()) if (d >= clip) return d;
        return m.durations().get(m.durations().size() - 1);
    }

    /** Độ phân giải gửi đi: mức người dùng chọn nếu model nhận, không thì 720P, không thì mức thấp nhất. */
    public static String resolution(VippromptCatalog.VideoModel m, String wanted) {
        if (wanted != null) for (String r : m.resolutions()) if (r.equalsIgnoreCase(wanted)) return r;
        for (String r : m.resolutions()) if (r.equalsIgnoreCase("720P")) return r;
        return m.resolutions().isEmpty() ? "720P" : m.resolutions().get(0);
    }

    /** Model có nhận ảnh tham chiếu (chế độ "reference") ở mức phân giải này không. */
    public static boolean allowsReference(VippromptCatalog.VideoModel m, String res) {
        List<String> modes = m.modes().get(VippromptCatalog.resKey(res));
        return modes == null || modes.contains("reference"); // thiếu thông tin → để Vipprompt tự kiểm
    }

    /** Body POST /v1/videos. images = link ảnh theo thứ tự Ảnh 1, 2… (gửi kiểu "全能参考" media[]). */
    public static Map<String, Object> videoBody(VippromptCatalog.VideoModel m, String prompt, int clipSeconds, String ratio, String res,
                                                List<String> images) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("model", m.id());
        b.put("prompt", prompt);
        b.put("resolution", resolution(m, res));
        b.put("duration", seconds(m, clipSeconds));
        b.put("ratio", m.ratios().isEmpty() || m.ratios().contains(ratio) ? ratio : m.ratios().contains("16:9") ? "16:9" : m.ratios().get(0));
        if (!images.isEmpty()) {
            List<Map<String, Object>> media = new ArrayList<>();
            for (String u : images) media.add(Map.of("type", "reference_image", "url", u));
            b.put("media", media);
        }
        return b;
    }

    /** Mã X-LF-Task-ID mới cho một task (chữ, số, gạch – tối đa 120 ký tự). */
    public static String newTaskId(String kind) {
        return "studio-" + kind + "-" + UUID.randomUUID();
    }

    public record VideoDone(String url) {}

    /** Video Vipprompt thất bại (task đã chạy xong – không phải lỗi mạng). */
    public static final class VideoFailed extends IOException {
        public VideoFailed(String m) {
            super(m);
        }
    }

    /** Hỏi tiến độ mỗi 10 giây tới khi xong; null = người dùng dừng. */
    public VideoDone await(VippromptClient c, String id, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        int netErrors = 0, notFound = 0, noUrl = 0;
        long next = System.currentTimeMillis() + 8_000;
        Instant deadline = Instant.now().plus(Duration.ofHours(6));
        while (true) {
            if (cancelled.getAsBoolean()) return null;
            if (System.currentTimeMillis() < next) {
                Thread.sleep(1000);
                continue;
            }
            Map<String, Object> t;
            try {
                t = c.video(id);
                netErrors = 0;
            } catch (VippromptException e) {
                if (e.status() == 404 && ++notFound < 6) { // tài liệu: 404 lần đầu có thể do lệnh gửi còn đang truyền
                    say.accept("Vipprompt chưa thấy task (404), xem lại sau 30s…");
                    next = System.currentTimeMillis() + 30_000;
                    continue;
                }
                if (e.status() == 429 || e.status() >= 500) {
                    int wait = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 30;
                    say.accept("Vipprompt bận (" + e.status() + "), xem lại tiến độ sau " + wait + "s");
                    next = System.currentTimeMillis() + wait * 1000L;
                    continue;
                }
                throw e;
            } catch (IOException e) {
                if (++netErrors > 30) throw e;
                say.accept("Lỗi mạng khi xem tiến độ Vipprompt (" + netErrors + "), thử lại sau 20s…");
                next = System.currentTimeMillis() + 20_000;
                continue;
            }
            String status = String.valueOf(Json.str(t, "status")).toLowerCase(Locale.ROOT);
            switch (status) {
                case "succeeded", "success", "completed" -> {
                    String url = Json.str(t, "video_url");
                    if (url == null || url.isBlank()) url = Json.str(t, "download_url");
                    if (url != null && !url.isBlank()) return new VideoDone(c.absolute(url));
                    if (++noUrl > 10) throw new IOException("Vipprompt báo xong task " + id + " nhưng không có link video");
                    say.accept("Vipprompt báo xong nhưng chưa có link video – xem lại sau 15s…");
                }
                case "failed", "failure", "error", "cancelled" -> {
                    String why = Json.str(t, "error", "message");
                    if (why == null) why = Json.str(t, "error");
                    String bill = Json.str(t, "billingStatus");
                    String refund = "released".equals(bill) ? " (đã hoàn 积分)" : "release_pending".equals(bill) ? " (đang hoàn 积分)" : "";
                    throw new VideoFailed("Vipprompt báo lỗi: " + (why != null && !why.isBlank() ? why : "không rõ lý do") + refund);
                }
                default -> {
                    String phase = Json.str(t, "phase");
                    say.accept("Vipprompt: " + phaseText(status, phase));
                }
            }
            if (Instant.now().isAfter(deadline)) throw new IOException("Vipprompt quá 6 giờ chưa xong task " + id + " (trạng thái " + status + ")");
            next = System.currentTimeMillis() + 10_000;
        }
    }

    static String phaseText(String status, String phase) {
        String p = phase == null ? "" : phase;
        return switch (p) {
            case "preparing" -> "đang chuẩn bị";
            case "submitting" -> "đang gửi lên máy tạo";
            case "confirming" -> "đang xác nhận";
            case "queued" -> "đang xếp hàng";
            case "generating" -> "đang tạo video";
            case "saving" -> "đang lưu video";
            case "settling" -> "đang tính tiền";
            default -> "queued".equals(status) ? "đang xếp hàng" : "running".equals(status) ? "đang tạo" : "đã nhận task";
        };
    }

    // ---------- ảnh ----------

    /**
     * Tạo một ảnh bằng model ảnh Vipprompt ("vp:…"), lưu vào target. Ảnh tham chiếu tải lên /v1/reference-media rồi gửi link.
     * Mã task (X-LF-Task-ID) được nhớ trước khi gửi: lần thử lại theo dõi tiếp task cũ, không tính tiền 2 lần.
     */
    public void makeImage(String modelId, String prompt, String ratio, String level, List<Path> refs, Path target, Consumer<String> say,
                          ark.service.ImageJobMemo memo) throws IOException, InterruptedException {
        String model = modelId.startsWith(VippromptCatalog.IMAGE_PREFIX) ? modelId.substring(VippromptCatalog.IMAGE_PREFIX.length()) : modelId;
        VippromptCatalog.ImageModel im = VippromptCatalog.image(model);
        VippromptClient c = client();
        String fp = ark.service.ImageJobMemo.fingerprint("vp:" + model, prompt, String.valueOf(level), refs);
        String oldJob = memo.payload("vp-job", fp);
        if (oldJob != null) {
            say.accept("Vipprompt: theo dõi tiếp task ảnh đã gửi " + oldJob + " (không gửi lại, không tính tiền 2 lần)…");
            if (pollImage(c, oldJob, "Vipprompt " + model, target, say, memo)) return;
            say.accept("Vipprompt chưa có task ảnh này – gửi lại cùng mã (không tính tiền 2 lần)…");
        }
        if (im != null && im.maxImages() > 0 && refs.size() > im.maxImages()) {
            throw new IllegalArgumentException(model + " chỉ nhận tối đa " + im.maxImages() + " ảnh tham chiếu, mã này có " + refs.size()
                    + " – đổi model ảnh Vipprompt trong Cấu hình chạy");
        }
        List<String> urls = new ArrayList<>();
        for (Path p : refs) urls.add(uploadImage(p, say));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("prompt", prompt);
        body.put("n", 1);
        String size = level == null ? "2K" : level;
        if (im != null && !im.resolutions().isEmpty() && !im.resolutions().contains(size)) size = im.resolutions().get(0);
        body.put("resolution", size);
        body.put("aspect_ratio", im != null && !im.ratios().isEmpty() && !im.ratios().contains(ratio) ? im.ratios().get(0) : ratio);
        if (!urls.isEmpty()) body.put("image", urls);
        String what = "Vipprompt " + model + (refs.isEmpty() ? "" : " · " + refs.size() + " ảnh tham chiếu");
        String taskId = oldJob != null ? oldJob : newTaskId("img");
        memo.remember("vp-job", fp, taskId);
        Map<String, Object> r = null;
        for (int attempt = 1; r == null; attempt++) {
            say.accept(what + " – đang gửi…");
            try {
                r = c.createImage(!urls.isEmpty(), body, taskId);
            } catch (VippromptException e) {
                if (e.status() == 429 && attempt < 20) {
                    int wait = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 30;
                    say.accept(what + " – Vipprompt đang bận (429), chờ " + wait + "s rồi gửi…");
                    Thread.sleep(wait * 1000L);
                    continue;
                }
                // 5xx: có thể đã nhận – gửi lại cùng X-LF-Task-ID + cùng nội dung là an toàn (trùng thì trả task cũ)
                if (e.status() >= 500 && attempt < 5) {
                    Thread.sleep(10_000L * attempt);
                    continue;
                }
                if (e.status() == 409) break; // trùng mã: task đã có → theo dõi
                if (e.status() < 500) memo.forget(); // 5xx: có thể đã nhận → giữ mã
                throw e;
            } catch (IOException e) {
                if (attempt >= 4) throw e; // giữ mã task: lần thử sau theo dõi tiếp
                say.accept(what + " – mất kết nối lúc gửi, gửi lại (cùng mã task, không tính tiền 2 lần)…");
                Thread.sleep(5000L * attempt);
            }
        }
        String id = r == null ? taskId : firstNonBlank(Json.str(r, "id"), Json.str(r, "task_id"), Json.str(r, "taskId"), taskId);
        if (!id.equals(taskId)) memo.remember("vp-job", fp, id);
        log.info("Vipprompt ảnh: task {} ({})", id, what);
        // một số model trả ảnh ngay (không bất đồng bộ)
        if (r != null && saveIfDone(c, r, target)) {
            memo.forget();
            return;
        }
        if (!pollImage(c, id, what, target, say, memo)) throw new IOException("Vipprompt không thấy task ảnh vừa gửi " + id);
    }

    /** true = đã lưu ảnh; false = Vipprompt không có task này (404 nhiều lần). */
    private boolean pollImage(VippromptClient c, String id, String what, Path target, Consumer<String> say, ark.service.ImageJobMemo memo)
            throws IOException, InterruptedException {
        Instant start = Instant.now();
        Instant deadline = start.plus(Duration.ofMinutes(40));
        int errors = 0, notFound = 0;
        while (true) {
            Thread.sleep(4000);
            Map<String, Object> st;
            try {
                st = c.image(id);
                errors = 0;
            } catch (VippromptException e) {
                if (e.status() == 404) {
                    if (++notFound >= 8) return false;
                    continue;
                }
                if ((e.status() == 429 || e.status() >= 500) && ++errors <= 20) continue;
                throw e;
            } catch (IOException e) {
                if (++errors <= 20) continue;
                throw e;
            }
            String status = String.valueOf(Json.str(st, "status")).toLowerCase(Locale.ROOT);
            long sec = Duration.between(start, Instant.now()).toSeconds();
            switch (status) {
                case "success", "succeeded", "completed" -> {
                    say.accept("Vipprompt đã tạo xong – đang tải ảnh về…");
                    if (!saveIfDone(c, st, target)) throw new IOException("Vipprompt báo xong nhưng không có ảnh: " + Json.write(st));
                    memo.forget();
                    return true;
                }
                case "failed", "failure", "error", "cancelled" -> {
                    memo.forget();
                    String why = Json.str(st, "error", "message");
                    if (why == null) why = Json.str(st, "error");
                    throw new VippromptException(422, "Vipprompt tạo ảnh thất bại: " + (why == null ? "không rõ lý do" : why), null);
                }
                default -> say.accept(what + " – đang tạo ảnh · " + sec / 60 + ":" + String.format("%02d", sec % 60));
            }
            if (Instant.now().isAfter(deadline)) throw new IOException("Vipprompt quá 40 phút chưa xong task ảnh " + id);
        }
    }

    /** Lưu ảnh đầu tiên trong data[] (url hoặc b64_json); false = chưa có ảnh. */
    private static boolean saveIfDone(VippromptClient c, Map<String, Object> r, Path target) throws IOException, InterruptedException {
        List<?> data = Json.list(r, "data");
        if (data.isEmpty()) return false;
        String url = Json.str(data.get(0), "url");
        if (url != null && !url.isBlank()) {
            c.download(url, target);
            return true;
        }
        String b64 = Json.str(data.get(0), "b64_json");
        if (b64 != null && !b64.isBlank()) {
            Files.createDirectories(target.getParent());
            Files.write(target, java.util.Base64.getDecoder().decode(b64.replaceFirst("^data:[^,]*,", "")));
            return true;
        }
        return false;
    }

    private static String firstNonBlank(String... s) {
        for (String x : s) if (x != null && !x.isBlank()) return x;
        return null;
    }
}
