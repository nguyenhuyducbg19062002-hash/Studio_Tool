package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.dto.JobDto;
import ark.entity.GeneratedFile;
import ark.integration.boyesir.BoyesirClient;
import ark.integration.boyesir.BoyesirException;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.SavedOutput;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * boyesir.com: API key "sk-…" lưu trong config.properties. Danh sách model + giá lấy trực tiếp từ /api/model-pricing (không
 * cần key, lưu tạm 10 phút). Ảnh tham chiếu trên máy được tải lên kho tạm của boyesir (/api/ai/upload, giữ 12 giờ) để lấy link.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BoyesirService {
    public static final String DEFAULT_MODEL = "nd-seedance-2.0-720p";
    public static final List<String> RATIOS = List.of("16:9", "9:16", "1:1", "4:3", "3:4", "21:9");
    /** Giới hạn của API công khai cho mỗi yêu cầu (thừa bị cắt bớt không báo). */
    public static final int MAX_IMAGES = 9;
    public static final int MAX_VIDEOS = 3;
    public static final int MAX_AUDIOS = 10;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final Pattern RES = Pattern.compile("(?i)(480p|540p|720p|768p|1080p|2k|4k)");

    /**
     * Model video của boyesir. resolutions: các độ phân giải model nhận (rỗng = không gửi resolution); min/max/defaultDuration
     * tính bằng giây; price: chữ mô tả giá (CNY); family: nhóm (Seedance, Kling…) để lọc trên giao diện.
     */
    public record Model(String id, String family, String kind, List<String> resolutions, int min, int max, int defaultDuration,
                        String price) {}

    private final Config config;
    private final JobService jobs;
    private final FileLibraryService fileLibrary;

    public boolean configured() {
        return !config.boyesirKey().isEmpty();
    }

    public BoyesirClient client() {
        if (!configured()) throw new IllegalStateException("Chưa nhập API key boyesir – vào Cài đặt › boyesir");
        return new BoyesirClient(config.boyesirBaseUrl(), config.boyesirKey());
    }

    public void save(String key) throws IOException {
        if (key != null && !key.isBlank() && !key.contains("…")) config.setBoyesirKey(key.trim());
        config.save();
        uploads.clear();
    }

    public void clear() throws IOException {
        config.setBoyesirKey("");
        config.save();
        uploads.clear();
    }

    /**
     * Kiểm tra key: hỏi hạn mức (kiểu New API) rồi thử xem một task không có thật – 401 = key sai, 404 = key đúng.
     * Trả {ok, balance?, models}.
     */
    public Map<String, Object> status() throws IOException, InterruptedException {
        BoyesirClient c = client();
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            Map<String, Object> s = c.subscription();
            Object hard = Json.path(s, "hard_limit_usd");
            if (hard instanceof Number n && n.doubleValue() < 1e8) out.put("balance", n);
        } catch (BoyesirException e) {
            if (e.status() == 401) throw new BoyesirException(401, "API key boyesir sai hoặc đã bị xoá");
        } catch (IOException e) {
            log.debug("boyesir subscription: {}", e.getMessage());
        }
        try {
            c.task("ark-key-check");
        } catch (BoyesirException e) {
            if (e.status() == 401 || e.status() == 403) throw new BoyesirException(e.status(), "API key boyesir sai hoặc đã bị xoá (" + e.getMessage() + ")");
        }
        out.put("ok", true);
        try {
            out.put("models", models(false).size());
        } catch (Exception e) {
            out.put("models", 0);
        }
        return out;
    }

    // ---------- model + giá ----------

    private volatile List<Model> modelCache = List.of();
    private volatile Instant modelCacheAt = Instant.EPOCH;

    /** Danh sách model video (bảng giá trực tiếp của boyesir, lưu tạm 10 phút). Lỗi mạng mà đã có bản cũ thì dùng bản cũ. */
    public List<Model> models(boolean fresh) throws IOException, InterruptedException {
        if (!fresh && !modelCache.isEmpty() && modelCacheAt.isAfter(Instant.now().minus(Duration.ofMinutes(10)))) return modelCache;
        try {
            List<Model> list = parseModels(new BoyesirClient(config.boyesirBaseUrl(), null).pricing());
            if (!list.isEmpty()) {
                modelCache = list;
                modelCacheAt = Instant.now();
            }
            return list.isEmpty() ? modelCache : list;
        } catch (IOException e) {
            if (!modelCache.isEmpty()) return modelCache;
            throw e;
        }
    }

    /** Model theo id (không có trong bảng giá → model tự nhập: 4–15 giây, không gửi resolution trừ khi tên có). */
    public Model model(String id) {
        String m = id == null || id.isBlank() ? DEFAULT_MODEL : id.trim();
        List<Model> list = modelCache;
        if (list.isEmpty()) {
            try {
                list = models(false);
            } catch (Exception e) {
                list = List.of();
            }
        }
        return list.stream().filter(x -> x.id().equals(m)).findFirst().orElseGet(() -> custom(m));
    }

    static Model custom(String id) {
        Matcher r = RES.matcher(id);
        return new Model(id, family(id), "custom", r.find() ? List.of(r.group(1).toLowerCase(Locale.ROOT)) : List.of(), 4, 15, 5, "model tự nhập");
    }

    public static List<Model> parseModels(Map<String, Object> pricing) {
        String cur = Json.str(pricing, "currency");
        String unit = cur == null || cur.equals("CNY") ? "¥" : cur + " ";
        List<Model> out = new ArrayList<>();
        for (Object o : Json.list(pricing, "models")) {
            String id = Json.str(o, "model");
            if (id == null || id.isBlank()) continue;
            String kind = String.valueOf(Json.str(o, "kind"));
            List<String> res = new ArrayList<>();
            String price;
            switch (kind) {
                case "sec" -> {
                    Object rates = Json.path(o, "rates");
                    StringBuilder p = new StringBuilder();
                    if (rates instanceof Map<?, ?> m) {
                        for (Map.Entry<?, ?> e : m.entrySet()) {
                            String k = String.valueOf(e.getKey());
                            if (k.endsWith("_v")) continue;
                            res.add(k.toLowerCase(Locale.ROOT));
                            if (p.length() > 0) p.append(" · ");
                            p.append(k).append(' ').append(unit).append(num(e.getValue())).append("/giây");
                        }
                    }
                    price = p.toString();
                }
                case "item_by_res" -> {
                    Object prices = Json.path(o, "prices");
                    StringBuilder p = new StringBuilder();
                    if (prices instanceof Map<?, ?> m) {
                        for (Map.Entry<?, ?> e : m.entrySet()) {
                            res.add(String.valueOf(e.getKey()).toLowerCase(Locale.ROOT));
                            if (p.length() > 0) p.append(" · ");
                            p.append(e.getKey()).append(' ').append(unit).append(num(e.getValue())).append("/video");
                        }
                    }
                    price = p.toString();
                }
                case "item_tiered" -> price = unit + num(Json.path(o, "price_lo")) + "–" + num(Json.path(o, "price_hi")) + "/video";
                default -> price = unit + num(Json.path(o, "price")) + "/video";
            }
            if (res.isEmpty()) {
                Matcher r = RES.matcher(id);
                if (r.find()) res.add(r.group(1).toLowerCase(Locale.ROOT));
            }
            Long def = Json.lng(o, "default_duration");
            Long max = Json.lng(o, "max_duration");
            int mx = max != null && max > 0 ? max.intValue() : 15;
            int d = def != null && def > 0 ? def.intValue() : Math.min(5, mx);
            out.add(new Model(id, family(id), kind, List.copyOf(res), Math.min(4, mx), mx, Math.min(d, mx), price));
        }
        out.sort(Comparator.comparing(Model::family).thenComparing(Model::id, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    static String family(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        if (s.contains("seed") || s.contains("seadanco") || s.matches(".*(^|[-_])(sd|vs)[-_.]?\\d.*") || s.contains("sd2") || s.contains("sd-")) {
            return "Seedance";
        }
        if (s.contains("kling")) return "Kling";
        if (s.contains("wan") || s.contains("弯")) return "Wan";
        if (s.contains("hailuo") || s.contains("minimax") || s.contains("h3video")) return "MiniMax / Hailuo";
        if (s.contains("magi")) return "Magi";
        if (s.contains("muse")) return "Muse";
        if (s.contains("grok")) return "Grok";
        if (s.contains("vidu")) return "Vidu";
        return "Khác";
    }

    private static String num(Object v) {
        if (!(v instanceof Number n)) return "?";
        double d = n.doubleValue();
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(Math.round(d * 1000) / 1000.0);
    }

    /** Thời lượng clip → giây gửi lên (kẹp trong [min, max] của model). */
    public static int seconds(Model m, int clip) {
        return Math.max(m.min(), Math.min(m.max(), clip <= 0 ? m.defaultDuration() : clip));
    }

    /** Độ phân giải gửi lên: giá trị chọn nếu model nhận, không thì mức đầu tiên của model (null = không gửi). */
    public static String resolution(Model m, String wanted) {
        if (m.resolutions().isEmpty()) return null;
        if (wanted != null && m.resolutions().contains(wanted.toLowerCase(Locale.ROOT))) return wanted.toLowerCase(Locale.ROOT);
        return m.resolutions().get(0);
    }

    // ---------- tải file tham chiếu lên ----------

    private record Uploaded(String url, Instant at) {}

    /** đường dẫn|cỡ|giờ sửa → link đã tải lên (boyesir giữ 12 giờ; dùng lại trong 10 giờ). */
    private final Map<String, Uploaded> uploads = new ConcurrentHashMap<>();
    private final Map<String, Object> uploadLocks = new ConcurrentHashMap<>();

    /** Link công khai cho một file trên máy (tải lên một lần dù nhiều clip cùng dùng). Phí của boyesir: ảnh ¥0.01, video ¥0.05. */
    public String upload(Path file, Consumer<String> say) throws Exception {
        Path p = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException("File tham chiếu không còn trên máy: " + p.getFileName());
        String key = p + "|" + Files.size(p) + "|" + Files.getLastModifiedTime(p).toMillis();
        synchronized (uploadLocks.computeIfAbsent(key, k -> new Object())) {
            Uploaded u = uploads.get(key);
            if (u != null && u.at().isAfter(Instant.now().minus(Duration.ofHours(10)))) return u.url();
            say.accept("Tải " + p.getFileName() + " lên boyesir…");
            String url = client().upload(p);
            uploads.put(key, new Uploaded(url, Instant.now()));
            return url;
        }
    }

    /** Bỏ các link đã tải lên (boyesir không đọc được link cũ → lần sau tải lại). */
    public void forgetUploads() {
        uploads.clear();
    }

    // ---------- tạo + theo dõi một video ----------

    /** Yêu cầu tạo video: file tham chiếu là file trên máy (app tự tải lên) hoặc link http(s). */
    public record VideoRequest(String model, String prompt, int duration, String ratio, String resolution, Boolean generateAudio,
                               List<Object> images, List<Object> videos, List<Object> audios, Object firstFrame, Object lastFrame) {}

    /** Body POST /v1/videos/generations (tải file trên máy lên trước). */
    public Map<String, Object> payload(VideoRequest r, Consumer<String> say) throws Exception {
        Model m = model(r.model());
        if (r.prompt() == null || r.prompt().isBlank()) throw new IllegalArgumentException("Chưa nhập prompt");
        if (r.images() != null && r.images().size() > MAX_IMAGES) {
            throw new IllegalArgumentException("boyesir nhận tối đa " + MAX_IMAGES + " ảnh tham chiếu mỗi video (đang có " + r.images().size() + ")");
        }
        if (r.videos() != null && r.videos().size() > MAX_VIDEOS) {
            throw new IllegalArgumentException("boyesir nhận tối đa " + MAX_VIDEOS + " video tham chiếu mỗi video (đang có " + r.videos().size() + ")");
        }
        if (r.audios() != null && r.audios().size() > MAX_AUDIOS) {
            throw new IllegalArgumentException("boyesir nhận tối đa " + MAX_AUDIOS + " âm thanh tham chiếu (đang có " + r.audios().size() + ")");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", m.id());
        body.put("prompt", r.prompt().trim());
        body.put("duration", seconds(m, r.duration()));
        if (r.ratio() != null && !r.ratio().isBlank()) body.put("ratio", r.ratio());
        String res = resolution(m, r.resolution());
        if (res != null) body.put("resolution", res);
        if (r.generateAudio() != null) body.put("generate_audio", r.generateAudio());
        List<String> images = urls(r.images(), say);
        if (!images.isEmpty()) body.put("images", images);
        List<String> videos = urls(r.videos(), say);
        if (!videos.isEmpty()) body.put("videos", videos);
        List<String> audios = urls(r.audios(), say);
        if (!audios.isEmpty()) body.put("audios", audios);
        if (r.firstFrame() != null && !String.valueOf(r.firstFrame()).isBlank()) body.put("first_frame_url", url(r.firstFrame(), say));
        if (r.lastFrame() != null && !String.valueOf(r.lastFrame()).isBlank()) body.put("last_frame_url", url(r.lastFrame(), say));
        return body;
    }

    private List<String> urls(List<Object> refs, Consumer<String> say) throws Exception {
        List<String> out = new ArrayList<>();
        if (refs == null) return out;
        for (Object o : refs) if (o != null && !String.valueOf(o).isBlank()) out.add(url(o, say));
        return out;
    }

    /** Tham chiếu → link: http(s) giữ nguyên; file:&lt;id&gt; của thư viện / Path / đường dẫn → tải lên. */
    private String url(Object ref, Consumer<String> say) throws Exception {
        if (ref instanceof Path p) return upload(p, say);
        if (ref instanceof GeneratedFile f) return upload(fileLibrary.pathOf(f), say);
        String r = String.valueOf(ref).trim();
        if (r.startsWith("http://") || r.startsWith("https://")) return r;
        if (r.startsWith("asset://")) {
            throw new IllegalArgumentException("boyesir không nhận asset:// của BytePlus – chọn file trên máy / trong thư viện hoặc link http(s)");
        }
        if (r.startsWith("data:")) return uploadDataUri(r, say);
        Path p;
        if (r.startsWith(FileLibraryService.FILE_REF_PREFIX)) {
            p = fileLibrary.pathOf(fileLibrary.get(Long.valueOf(r.substring(FileLibraryService.FILE_REF_PREFIX.length()))));
        } else {
            p = Path.of(r);
        }
        return upload(p, say);
    }

    /** File chọn từ máy trên trang Tạo video (data:…;base64,…) → file tạm → tải lên. */
    private String uploadDataUri(String uri, Consumer<String> say) throws Exception {
        int comma = uri.indexOf(',');
        if (comma < 0 || !uri.substring(0, comma).contains(";base64")) throw new IllegalArgumentException("File tham chiếu không hợp lệ");
        String mime = uri.substring(5, uri.indexOf(';'));
        String ext = switch (mime) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            case "video/mp4" -> ".mp4";
            case "video/quicktime" -> ".mov";
            case "video/webm" -> ".webm";
            case "audio/mpeg", "audio/mp3" -> ".mp3";
            case "audio/wav", "audio/x-wav" -> ".wav";
            case "audio/mp4", "audio/x-m4a" -> ".m4a";
            default -> mime.startsWith("image/") ? ".jpg" : ".bin";
        };
        byte[] data = java.util.Base64.getDecoder().decode(uri.substring(comma + 1).trim());
        Path tmp = Files.createTempFile("boyesir_ref_", ext);
        try {
            Files.write(tmp, data);
            say.accept("Tải file tham chiếu (" + (data.length / 1024) + " KB) lên boyesir…");
            return client().upload(tmp);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Gửi task (không tự gửi lại) → task_id. */
    public String submit(BoyesirClient c, Map<String, Object> body) throws IOException, InterruptedException {
        Map<String, Object> answer = c.create(body);
        String id = BoyesirClient.taskId(answer);
        if (id == null) ark.integration.SubmitRefused.check("boyesir", answer);
        if (id == null) throw new IOException("boyesir không trả về mã task – xem lịch sử trên boyesir.com/console");
        return id;
    }

    /** Kết quả theo dõi: url != null = xong; cancelled = người dùng dừng. */
    public record Outcome(String url, boolean cancelled) {}

    /** Theo dõi task tới khi xong / lỗi (5–10 giây hỏi một lần; mất mạng thì thử lại). Lỗi task → BoyesirTaskFailed. */
    public Outcome await(BoyesirClient c, String taskId, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        int netErrors = 0;
        int notFound = 0;
        long started = System.currentTimeMillis();
        while (true) {
            if (cancelled.getAsBoolean()) return new Outcome(null, true);
            Map<String, Object> t;
            try {
                t = c.task(taskId);
                netErrors = 0;
            } catch (BoyesirException e) {
                if (e.status() == 404 && ++notFound < 4) {
                    say.accept("boyesir chưa thấy task, xem lại sau 15s…");
                    sleep(15_000, cancelled);
                    continue;
                }
                if (e.status() != 429 && e.status() < 500) throw e;
                say.accept("boyesir bận (" + e.status() + "), xem lại tiến độ sau 20s");
                sleep(20_000, cancelled);
                continue;
            } catch (IOException e) {
                if (++netErrors > 30) throw e;
                say.accept("Lỗi mạng khi xem tiến độ (" + netErrors + "), thử lại sau 15s…");
                sleep(15_000, cancelled);
                continue;
            }
            Object task = Json.str(t, "status") == null && Json.path(t, "data") instanceof Map ? Json.path(t, "data") : t;
            String status = String.valueOf(Json.str(task, "status")).toLowerCase(Locale.ROOT);
            switch (status) {
                case "succeeded", "success", "completed", "done" -> {
                    String url = BoyesirClient.videoUrl(task);
                    if (url == null) throw new IOException("boyesir báo xong nhưng không có link video");
                    return new Outcome(url, false);
                }
                case "failed", "failure", "error", "cancelled", "canceled" -> throw new BoyesirTaskFailed(BoyesirClient.taskError(task));
                default -> {
                    long min = (System.currentTimeMillis() - started) / 60_000;
                    Object pct = Json.path(task, "progress");
                    say.accept("boyesir: " + (status.equals("queued") ? "đang xếp hàng" : status.equals("processing") ? "đang tạo" : status)
                            + (pct != null ? " (" + pct + "%)" : "") + (min > 0 ? " · " + min + " phút" : ""));
                }
            }
            sleep(8_000, cancelled);
        }
    }

    private static void sleep(long ms, BooleanSupplier cancelled) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && !cancelled.getAsBoolean()) Thread.sleep(500);
    }

    /** Task boyesir báo thất bại (đã hoàn tiền). */
    public static final class BoyesirTaskFailed extends IOException {
        public BoyesirTaskFailed(String reason) {
            super("boyesir báo lỗi: " + reason);
        }
    }

    // ---------- trang Tạo video ----------

    /** Trang Tạo video – chế độ boyesir: {prompt, model, ratio, resolution, duration, generateAudio, refImages, refVideos, refAudios, firstFrame, lastFrame}. */
    @SuppressWarnings("unchecked")
    public JobDto video(Map<String, Object> b) {
        client(); // báo ngay nếu chưa có key
        String prompt = b.get("prompt") == null ? null : String.valueOf(b.get("prompt"));
        if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("Chưa nhập prompt");
        Model m = model(str(b.get("model")));
        VideoRequest req = new VideoRequest(m.id(), prompt, num(b.get("duration"), m.defaultDuration()), str(b.get("ratio")),
                str(b.get("resolution")), b.get("generateAudio") instanceof Boolean x ? x : null,
                list(b.get("refImages")), list(b.get("refVideos")), list(b.get("refAudios")), b.get("firstFrame"), b.get("lastFrame"));
        if (req.images().size() > MAX_IMAGES) throw new IllegalArgumentException("boyesir nhận tối đa " + MAX_IMAGES + " ảnh tham chiếu");
        int count = Math.max(1, Math.min(10, num(b.get("count"), 1)));
        return jobs.create("video", "Tạo video – " + m.id() + " (boyesir)", new PaidAsk(PaidAsk.Via.BOYESIR, m.id(), prompt, PaidAsk.seen(b.get("paidSeen"))), ctx -> {
            BoyesirClient c = client();
            Map<String, Object> body = payload(req, ctx::log);
            ctx.log(m.id() + " · " + body.get("duration") + " giây" + (body.get("ratio") != null ? " · " + body.get("ratio") : "")
                    + (body.get("resolution") != null ? " · " + body.get("resolution") : "") + " · " + m.price());
            Path dir = config.outputDir().resolve("videos");
            Files.createDirectories(dir);
            for (int i = 1; i <= count; i++) {
                if (ctx.isCancelled()) return;
                String tag = count > 1 ? "Video " + i + "/" + count + ": " : "";
                ctx.log(tag + "Đang gửi task lên boyesir…");
                String taskId = ctx.send(() -> "boyesir:" + submit(c, body)).substring("boyesir:".length());
                ctx.log(tag + "Task " + taskId);
                Outcome o = await(c, taskId, s -> ctx.log(tag + s), ctx::isCancelled);
                if (o.cancelled()) {
                    ctx.log("Đã dừng theo dõi – boyesir không có lệnh huỷ nên task " + taskId + " vẫn chạy trên boyesir");
                    return;
                }
                // tên kèm mã task: 2 video xong cùng giây không đè lên nhau (25/12/2026)
                String shortTask = taskId.length() > 8 ? taskId.substring(taskId.length() - 8) : taskId;
                Path target = dir.resolve("boyesir_" + LocalDateTime.now().format(STAMP) + "_" + shortTask.replaceAll("[^A-Za-z0-9]", "")
                        + (count > 1 ? "_" + i : "") + ".mp4");
                ctx.log(tag + "Đang tải video về…");
                for (int attempt = 1; ; attempt++) { // video đã trả tiền, boyesir chỉ giữ ~2 giờ: tải lỗi thì thử lại vài lần
                    try {
                        c.download(o.url(), target);
                        break;
                    } catch (IOException e) {
                        if (attempt >= 4) throw e;
                        ctx.log(tag + "Tải video lỗi (" + e.getMessage() + ") – thử lại lần " + (attempt + 1) + " sau " + 15 * attempt + "s…");
                        Thread.sleep(15_000L * attempt);
                    }
                }
                GeneratedFile f = fileLibrary.record(new SavedOutput(target, o.url()), "boyesir-" + m.id(), prompt, "boyesir:" + taskId, ctx.getId());
                ctx.addFile(f);
                ctx.log(tag + "Đã lưu " + target.getFileName());
            }
        });
    }

    private static List<Object> list(Object o) {
        if (o instanceof List<?> l) return new ArrayList<>(l);
        if (o == null || String.valueOf(o).isBlank()) return new ArrayList<>();
        return new ArrayList<>(List.of(o));
    }

    private static String str(Object o) {
        return o == null || String.valueOf(o).isBlank() ? null : String.valueOf(o);
    }

    private static int num(Object o, int def) {
        try {
            return o == null ? def : (int) Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
