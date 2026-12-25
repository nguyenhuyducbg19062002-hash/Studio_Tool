package ark.service.oneroute;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.oneroute.OneRouteClient;
import ark.integration.oneroute.OneRouteException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 1Route (1route.dev) – nguồn Seedance thứ năm: video Seedance qua video.1route.dev và ảnh tham chiếu (GPT Image / Seedream /
 * Nano Banana) qua api.1route.dev. Mỗi nhóm một API key riêng (video / ảnh). Tài liệu: doc.1route.dev, video-doc.1route.dev.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OneRouteService {
    /** Model video Seedance công khai của 1Route (bảng 08/12/2026). durations = chỉ nhận đúng các mức này; null = min–max. */
    public record VideoModel(String id, String name, List<Integer> durations, int min, int max, int maxImages, List<String> ratios,
                             String price) {}

    private static final List<String> FIVE = List.of("16:9", "9:16", "1:1", "4:3", "3:4");
    private static final List<String> SIX = List.of("16:9", "9:16", "1:1", "4:3", "3:4", "21:9");

    public static final List<VideoModel> VIDEO_MODELS = List.of(
            new VideoModel("seedance-2.0-mini-720p", "Seedance 2.0 mini 720p", List.of(5, 10, 15), 5, 15, 9, SIX, "¥1.5/clip"),
            new VideoModel("seedance-2.0-slow-fast-flex-720p", "Seedance 2.0 fast flex 720p", List.of(5, 10, 15), 5, 15, 9, FIVE, "¥2.2/clip"),
            new VideoModel("seedance-2.0-slow-fast-15s-720p", "Seedance 2.0 fast 15s 720p", List.of(15), 15, 15, 9, FIVE, "¥1.75/clip"),
            new VideoModel("seedance-2.0-slow-mini-903-720p", "Seedance 2.0 mini-903 720p (10–15s)", null, 10, 15, 9, FIVE, "¥2/clip"),
            new VideoModel("seedance-2.5-slow-stable-native-720p", "Seedance 2.5 stable 720p (5–30s)", null, 5, 30, 30, FIVE, "¥6/clip"));
    public static final String DEFAULT_VIDEO_MODEL = "seedance-2.0-mini-720p";
    /** Prompt video tối đa (OpenAPI 1Route: maxLength 2000). */
    public static final int PROMPT_MAX = 2000;

    public static VideoModel videoModel(String id) {
        for (VideoModel m : VIDEO_MODELS) if (m.id().equals(id)) return m;
        return VIDEO_MODELS.get(0);
    }

    /** Số giây gửi 1Route cho clip dài {@code clip} giây: làm tròn lên mức gần nhất / kẹp trong min–max. */
    public static int seconds(VideoModel m, int clip) {
        if (m.durations() != null) {
            for (int d : m.durations()) if (d >= clip) return d;
            return m.durations().get(m.durations().size() - 1);
        }
        return Math.max(m.min(), Math.min(m.max(), clip));
    }

    // ---------- model ảnh ----------

    /** Mã model ảnh 1Route trong ô "Tạo ảnh tham chiếu": "1r:" + tên model Studio (openai/… hoặc google/…). */
    public static final String IMAGE_PREFIX = "1r:";
    private static final List<String> ALL_SIZES = List.of("1K", "2K", "4K");

    /** Giá theo bảng giá 1Route (doc.1route.dev/zh/docs/pricing, 17/12/2026 – nhóm 🎨 GPT Image / 🍌 Nano Banana), 元/ảnh. */
    public static final List<Models.ImageModel> IMAGE_MODELS = List.of(
            img("openai/gpt-image-2", "1Route · GPT Image 2 (ChatGPT) – 1K 0.02 · 2K 0.10 · 4K 0.15 元/ảnh", ALL_SIZES, 16),
            img("openai/gpt-image-2.6", "1Route · GPT Image 2.6 (ChatGPT) – 1K 0.02 · 2K 0.10 · 4K 0.20 元/ảnh", ALL_SIZES, 16),
            img("openai/gpt-image-2.5", "1Route · GPT Image 2.5 (ChatGPT) – 1K 0.02 · 2K 0.10 · 4K 0.20 元/ảnh", ALL_SIZES, 16),
            img("openai/seedream-5.5", "1Route · Seedream 5.5 – 2K 0.08 元/ảnh", List.of("2K"), 10),
            img("openai/seedream-5-pro", "1Route · Seedream 5 Pro – 0.08 元/ảnh", ALL_SIZES, 10),
            img("google/gemini-nano-banana-3", "1Route · Nano Banana 3 (Gemini) – 0.08 元/ảnh", ALL_SIZES, 10),
            img("google/gemini-3-pro-image", "1Route · Gemini 3 Pro Image (Nano Banana Pro) – 0.08 元/ảnh", ALL_SIZES, 10),
            img("google/gemini-3.1-flash-image", "1Route · Gemini 3.1 Flash Image – 0.08 元/ảnh", ALL_SIZES, 10));

    private static Models.ImageModel img(String id, String name, List<String> sizes, int maxRefs) {
        return new Models.ImageModel(IMAGE_PREFIX + id, name, sizes, sizes.contains("2K") ? "2K" : sizes.get(0), false, maxRefs, false);
    }

    public static boolean isImageModel(String id) {
        return id != null && id.startsWith(IMAGE_PREFIX);
    }

    public static Models.ImageModel imageModel(String id) {
        for (Models.ImageModel m : IMAGE_MODELS) if (m.id().equals(id)) return m;
        return null;
    }

    /**
     * Kích thước WxH cho model OpenAI theo tỉ lệ + mức (1K / 2K / 4K): cạnh dài 1536 / 2560 / 3840, bội số 16, tối đa 8.294.400
     * điểm ảnh (giới hạn 1Route). Tỉ lệ lạ → "auto".
     */
    static String openAiSize(String ratio, String level) {
        int longEdge = switch (level == null ? "2K" : level) {
            case "1K" -> 1536;
            case "4K" -> 3840;
            default -> 2560;
        };
        String[] p = ratio == null ? new String[0] : ratio.split(":");
        if (p.length != 2) return "auto";
        double a, b;
        try {
            a = Double.parseDouble(p[0]);
            b = Double.parseDouble(p[1]);
        } catch (NumberFormatException e) {
            return "auto";
        }
        if (a <= 0 || b <= 0 || Math.max(a, b) / Math.min(a, b) > 3) return "auto";
        int w, h;
        if (a >= b) {
            w = longEdge;
            h = (int) Math.round(longEdge * b / a / 16.0) * 16;
        } else {
            h = longEdge;
            w = (int) Math.round(longEdge * a / b / 16.0) * 16;
        }
        if ((long) w * h > 8_294_400L) { // 4K vuông / 4:3 vượt giới hạn điểm ảnh → thu nhỏ giữ tỉ lệ
            double f = Math.sqrt(8_294_400.0 / ((long) w * h));
            w = (int) Math.floor(w * f / 16) * 16;
            h = (int) Math.floor(h * f / 16) * 16;
        }
        return w + "x" + h;
    }

    // ---------- cấu hình ----------

    private final Config config;
    /** Địa chỉ API ảnh (test đổi sang máy chủ giả). */
    String imageBaseUrl = OneRouteClient.IMAGE_BASE;

    public boolean videoConfigured() {
        return !config.onerouteVideoKey().isEmpty();
    }

    public boolean imageConfigured() {
        return !config.onerouteImageKey().isEmpty();
    }

    public OneRouteClient videoClient() {
        if (!videoConfigured()) throw new IllegalStateException("Chưa nhập API key video 1Route – vào Tài khoản Seedance › 1Route");
        return cached(OneRouteClient.VIDEO_BASE, config.onerouteVideoKey());
    }

    public OneRouteClient imageClient() {
        if (!imageConfigured()) throw new IllegalStateException("Chưa nhập API key ảnh 1Route – vào Tài khoản Seedance › 1Route");
        return cached(imageBaseUrl, config.onerouteImageKey());
    }

    /** Dùng lại client (và kết nối HTTP của nó) theo địa chỉ + key – trước đây mỗi ảnh / clip tạo một HttpClient mới, không đóng. */
    private final java.util.Map<String, OneRouteClient> clients = new java.util.concurrent.ConcurrentHashMap<>();

    private OneRouteClient cached(String base, String key) {
        return clients.computeIfAbsent(base + "|" + key, k -> new OneRouteClient(base, key));
    }

    /** Lưu key (trống / dạng che "…" = giữ key cũ). */
    public void save(String videoKey, String imageKey) throws IOException {
        if (videoKey != null && !videoKey.isBlank() && !videoKey.contains("…")) config.setOnerouteVideoKey(videoKey.trim());
        if (imageKey != null && !imageKey.isBlank() && !imageKey.contains("…")) config.setOnerouteImageKey(imageKey.trim());
        config.save();
    }

    public void clear(boolean video, boolean image) throws IOException {
        if (video) config.setOnerouteVideoKey("");
        if (image) config.setOnerouteImageKey("");
        config.save();
    }

    /** Trạng thái: key nào đã có; key video kiểm bằng GET /v1/models (1Route không có API số dư). */
    public Map<String, Object> status(boolean check) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("videoKey", mask(config.onerouteVideoKey()));
        m.put("videoKeySet", videoConfigured());
        m.put("imageKey", mask(config.onerouteImageKey()));
        m.put("imageKeySet", imageConfigured());
        if (check && videoConfigured()) {
            try {
                List<String> ids = new ArrayList<>();
                for (Object x : Json.list(videoClient().models(), "data")) {
                    String id = Json.str(x, "id");
                    if (id != null) ids.add(id);
                }
                m.put("videoModels", ids);
                m.put("videoOk", true);
            } catch (Exception e) {
                m.put("videoOk", false);
                m.put("videoError", e.getMessage());
            }
        }
        List<Map<String, Object>> vm = new ArrayList<>();
        for (VideoModel v : VIDEO_MODELS) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", v.id());
            x.put("name", v.name());
            x.put("durations", v.durations());
            x.put("min", v.min());
            x.put("max", v.max());
            x.put("maxImages", v.maxImages());
            x.put("ratios", v.ratios());
            x.put("price", v.price());
            vm.add(x);
        }
        m.put("models", vm);
        return m;
    }

    private static String mask(String k) {
        if (k == null || k.isEmpty()) return "";
        return k.length() < 10 ? "…" : k.substring(0, 5) + "…" + k.substring(k.length() - 4);
    }

    // ---------- video ----------

    /** Body POST /v1/videos. images = link HTTPS công khai theo thứ tự Ảnh 1, 2… */
    public static Map<String, Object> videoBody(VideoModel m, String prompt, int clipSeconds, String ratio, boolean audio, List<String> images) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("model", m.id());
        b.put("prompt", prompt);
        b.put("seconds", seconds(m, clipSeconds));
        b.put("resolution", "720p");
        b.put("aspect_ratio", m.ratios().contains(ratio) ? ratio : "16:9");
        b.put("generate_audio", audio);
        if (!images.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (String u : images) list.add(Map.of("url", u, "role", "reference_image"));
            b.put("images", list);
        }
        return b;
    }

    /** Kết quả chờ video: link tải (có thể null → tải qua /content). */
    public record VideoDone(String url) {}

    /** Video 1Route thất bại / hết hạn (task đã chạy – không phải lỗi mạng). */
    public static final class VideoFailed extends IOException {
        public VideoFailed(String m) {
            super(m);
        }
    }

    /** Hỏi tiến độ mỗi 15 giây (tài liệu khuyên) tới khi xong; null = người dùng dừng. */
    public VideoDone await(OneRouteClient c, String id, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        int netErrors = 0, notFound = 0;
        long next = System.currentTimeMillis() + 10_000;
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
            } catch (OneRouteException e) {
                if (e.status() == 404 && ++notFound < 5) {
                    say.accept("1Route chưa thấy task (404), xem lại sau 30s…");
                    next = System.currentTimeMillis() + 30_000;
                    continue;
                }
                if (e.status() == 429 || e.status() >= 500) {
                    int wait = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 30;
                    say.accept("1Route bận (" + e.status() + "), xem lại tiến độ sau " + wait + "s");
                    next = System.currentTimeMillis() + wait * 1000L;
                    continue;
                }
                throw e;
            } catch (IOException e) {
                if (++netErrors > 30) throw e;
                say.accept("Lỗi mạng khi xem tiến độ 1Route (" + netErrors + "), thử lại sau 20s…");
                next = System.currentTimeMillis() + 20_000;
                continue;
            }
            String status = String.valueOf(Json.str(t, "status")).toLowerCase(Locale.ROOT);
            switch (status) {
                case "completed" -> {
                    String url = Json.str(t, "metadata", "url");
                    if (url == null) url = Json.str(t, "url");
                    return new VideoDone(url);
                }
                case "failed" -> {
                    String why = Json.str(t, "error", "message");
                    String code = Json.str(t, "error", "code");
                    throw new VideoFailed("1Route báo lỗi: " + (why != null ? why : "không rõ lý do") + (code != null ? " (" + code + ")" : ""));
                }
                case "expired" -> throw new VideoFailed("1Route: task đã hết hạn (bộ nhớ tạm của 1Route đã xoá) – tạo lại clip");
                default -> {
                    Object pct = Json.path(t, "progress");
                    say.accept("1Route: " + ("queued".equals(status) ? "đang xếp hàng" : "in_progress".equals(status) ? "đang tạo" : status)
                            + (pct != null ? " (" + pct + "%)" : ""));
                }
            }
            if (Instant.now().isAfter(deadline)) throw new IOException("1Route quá 6 giờ chưa xong task " + id + " (trạng thái " + status + ")");
            next = System.currentTimeMillis() + 15_000;
        }
    }

    /** Tải video về: link ký sẵn của task, hỏng / hết hạn thì qua /v1/videos/{id}/content (kèm key). */
    public void download(OneRouteClient c, String id, String url, Path target) throws IOException, InterruptedException {
        if (url != null && !url.isBlank()) {
            try {
                c.download(url, target);
                return;
            } catch (IOException e) {
                log.info("1Route: link video {} hỏng ({}) – tải qua /content", id, e.getMessage());
            }
        }
        c.download(OneRouteClient.VIDEO_BASE + "/v1/videos/" + java.net.URLEncoder.encode(id, java.nio.charset.StandardCharsets.UTF_8)
                + "/content", target);
    }

    // ---------- ảnh ----------

    /**
     * Tạo một ảnh bằng model ảnh 1Route (job Studio bất đồng bộ), lưu vào target. Ảnh tham chiếu gửi thẳng dạng dataUrl (không cần
     * chỗ để ảnh). Gửi kèm Idempotency-Key: mất kết nối lúc gửi thì gửi lại cùng khoá, 1Route không tạo / tính tiền 2 lần.
     */
    /** Số lệnh gửi job ảnh (POST kèm ảnh tham chiếu) cùng lúc tới 1Route – gửi dồn ~50 lệnh là bị 524. */
    static final java.util.concurrent.Semaphore SUBMIT_GATE = new java.util.concurrent.Semaphore(8, true);

    public void makeImage(String modelId, String prompt, String ratio, String level, List<Path> refs, Path target, Consumer<String> say)
            throws IOException, InterruptedException {
        makeImage(modelId, prompt, ratio, level, refs, target, say, ark.service.ImageJobMemo.NONE);
    }

    public void makeImage(String modelId, String prompt, String ratio, String level, List<Path> refs, Path target, Consumer<String> say,
                          ark.service.ImageJobMemo memo) throws IOException, InterruptedException {
        String model = modelId.startsWith(IMAGE_PREFIX) ? modelId.substring(IMAGE_PREFIX.length()) : modelId;
        OneRouteClient c = imageClient();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("prompt", prompt);
        if (model.startsWith("google/")) {
            body.put("resolution", level == null ? "2K" : level);
            body.put("aspect_ratio", ratio);
        } else {
            body.put("size", openAiSize(ratio, level));
        }
        String fp = ark.service.ImageJobMemo.fingerprint(model, prompt, String.valueOf(body.get(model.startsWith("google/") ? "resolution" : "size")), refs);
        String oldJob = memo.payload("1r-job", fp);
        if (oldJob != null) { // job đã gửi ở lần trước (đã giữ tiền) – theo dõi tiếp, không gửi mới
            say.accept("1Route: theo dõi tiếp job ảnh đã gửi " + oldJob + " (không gửi lại, không tính tiền 2 lần)…");
            log.info("1Route ảnh: theo dõi tiếp job {}", oldJob);
            pollImage(c, oldJob, "1Route " + model, target, say, memo);
            return;
        }
        if (!refs.isEmpty()) {
            // 25/12/2026: ảnh tham chiếu PNG ~2 MB gửi nguyên dạng base64 × ~56 luồng → 1Route không nhận kịp 100s → 524 hàng loạt.
            // Gửi bản JPEG thu nhỏ (cạnh dài ≤ 2048 px, như 888API).
            List<Map<String, Object>> images = new ArrayList<>();
            for (Path p : refs) {
                Path small = ark.service.Api888Service.uploadCopy(p);
                try {
                    images.add(Map.of("dataUrl", dataUrl(small)));
                } finally {
                    if (!small.equals(p)) Files.deleteIfExists(small);
                }
            }
            body.put("images", images);
        }
        String what = "1Route " + model + (refs.isEmpty() ? "" : " · " + refs.size() + " ảnh tham chiếu");
        String oldKey = memo.payload("1r-key", fp); // lần trước gửi chưa rõ kết quả → gửi lại cùng khoá, 1Route không tạo job thứ 2
        String key = oldKey != null ? oldKey : UUID.randomUUID().toString().replace("-", "");
        memo.remember("1r-key", fp, key);
        Map<String, Object> job = null;
        Instant giveUp = Instant.now().plus(Duration.ofMinutes(30));
        for (int attempt = 1; job == null; attempt++) {
            say.accept(what + " – đang gửi…");
            try {
                SUBMIT_GATE.acquire(); // chỉ vài lệnh tải lên cùng lúc; các luồng khác chờ tới lượt (job chạy song song bình thường)
                try {
                    job = c.submitImageJob(!refs.isEmpty(), body, key);
                } finally {
                    SUBMIT_GATE.release();
                }
            } catch (OneRouteException e) {
                if (e.status() == 429 && Instant.now().isBefore(giveUp)) { // hết hạn mức đồng thời: chưa nhận → chờ rồi gửi lại
                    int wait = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : 30;
                    say.accept(what + " – 1Route đang đủ việc (429), chờ " + wait + "s rồi gửi…");
                    Thread.sleep(wait * 1000L);
                    continue;
                }
                // 5xx (vd 524 Cloudflare: 1Route trả lời chậm quá 100s) – có thể 1Route đã nhận; gửi lại cùng Idempotency-Key là an toàn
                if (e.status() >= 500 && attempt < 6) {
                    say.accept(what + " – 1Route lỗi máy chủ (" + e.status() + "), gửi lại sau " + 10 * attempt + "s (cùng khoá, không tính tiền 2 lần)…");
                    Thread.sleep(10_000L * attempt);
                    continue;
                }
                throw e;
            } catch (IOException e) { // mất kết nối: gửi lại cùng Idempotency-Key là an toàn
                if (attempt >= 4) throw e;
                say.accept(what + " – mất kết nối lúc gửi, gửi lại (cùng khoá, không tính tiền 2 lần)…");
                Thread.sleep(5000L * attempt);
            }
        }
        String jobId = Json.str(job, "jobId");
        if (jobId == null) throw new IOException("1Route nhận ảnh nhưng không trả jobId: " + Json.write(job));
        log.info("1Route ảnh: job {} ({})", jobId, what);
        memo.remember("1r-job", fp, jobId);
        pollImage(c, jobId, what, target, say, memo);
    }

    /** Hỏi tiến độ job ảnh tới khi xong rồi lưu ảnh; job hỏng / bị huỷ thì quên job (lần sau được gửi mới). */
    private void pollImage(OneRouteClient c, String jobId, String what, Path target, Consumer<String> say, ark.service.ImageJobMemo memo)
            throws IOException, InterruptedException {
        Instant start = Instant.now();
        Instant deadline = start.plus(Duration.ofMinutes(40));
        int errors = 0;
        while (true) {
            Thread.sleep(3000);
            Map<String, Object> st;
            try {
                st = c.imageJob(jobId);
                errors = 0;
            } catch (OneRouteException e) {
                if ((e.status() == 429 || e.status() >= 500) && ++errors <= 20) continue;
                throw e;
            } catch (IOException e) {
                if (++errors <= 20) continue;
                throw e;
            }
            String phase = String.valueOf(Json.str(st, "phase")).toLowerCase(Locale.ROOT);
            long sec = Duration.between(start, Instant.now()).toSeconds();
            switch (phase) {
                case "completed" -> {
                    say.accept("1Route đã tạo xong – đang tải ảnh về…");
                    Map<String, Object> result = null;
                    for (int i = 1; result == null; i++) {
                        try {
                            result = c.imageJobResult(jobId);
                        } catch (OneRouteException e) {
                            if (e.status() < 500 && e.status() != 429 || i >= 5) throw e;
                            Thread.sleep(10_000L * i);
                        } catch (IOException e) {
                            if (i >= 5) throw e;
                            Thread.sleep(10_000L * i);
                        }
                    }
                    saveFirstImage(c, result, target);
                    memo.forget();
                    return;
                }
                case "failed" -> {
                    memo.forget();
                    throw new OneRouteException(422, Json.str(st, "error", "code"),
                        "1Route tạo ảnh thất bại: " + String.valueOf(Json.str(st, "error", "message")), null);
                }
                case "cancelled" -> {
                    memo.forget();
                    throw new OneRouteException(409, "cancelled", "1Route đã huỷ job ảnh " + jobId, null);
                }
                default -> say.accept(what + " – " + ("running".equals(phase) ? "đang tạo ảnh" : "đang xếp hàng") + " · "
                        + sec / 60 + ":" + String.format("%02d", sec % 60));
            }
            if (Instant.now().isAfter(deadline)) throw new IOException("1Route quá 40 phút chưa xong job ảnh " + jobId);
        }
    }

    private static void saveFirstImage(OneRouteClient c, Map<String, Object> result, Path target) throws IOException, InterruptedException {
        List<?> images = Json.list(result, "images");
        if (images.isEmpty()) throw new IOException("1Route không trả ảnh nào: " + Json.write(result));
        Object first = images.get(0);
        String b64 = Json.str(first, "base64");
        Files.createDirectories(target.getParent());
        if (b64 != null && !b64.isBlank()) {
            String data = b64.startsWith("data:") && b64.contains(",") ? b64.substring(b64.indexOf(',') + 1) : b64;
            Files.write(target, Base64.getMimeDecoder().decode(data));
            return;
        }
        String url = Json.str(first, "url");
        if (url == null || url.isBlank()) throw new IOException("1Route không trả link ảnh: " + Json.write(result));
        c.download(url, target);
    }

    /** data:image/…;base64,… của file ảnh trên máy. */
    static String dataUrl(Path p) throws IOException {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        String mime = n.endsWith(".png") ? "image/png" : n.endsWith(".webp") ? "image/webp" : "image/jpeg";
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(p));
    }
}
