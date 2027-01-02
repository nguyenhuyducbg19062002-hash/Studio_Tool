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
 * 888API (888api.xin): API key "sk-…" lưu trong config.properties. Ảnh tham chiếu phải là link HTTPS công khai nên ảnh
 * trên máy được tải lên nơi chứa tạm (TOS riêng tư của BytePlus – link có chữ ký 48 giờ, hoặc Litterbox 72 giờ),
 * đặt theo thư mục của từng dự án – không đẩy vào thư viện Virtual Portrait.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Api888Service {
    /**
     * Model video 888API dùng cho kịch bản (theo bảng giá trong tài liệu 888api.xin/docs). durations = các mức cố định
     * (null = mọi giá trị từ min tới max); promptMax 0 = không rõ (để máy chủ kiểm tra).
     */
    public record Model(String id, String name, int min, int max, List<Integer> durations, String resolution,
                        List<String> ratios, int maxImages, int promptMax, String imageField, String note,
                        /** "2.0" | "2.5" | "" — dòng Seedance, cho nút lọc nhanh */ String family,
                        /** LIVE = đang có trong bảng giá 888API · OFF = không còn trong bảng giá (gỡ / bảo trì) · "" = chưa lấy được bảng giá */ String status,
                        /** chữ để tìm (tags + mô tả gốc của 888API) */ String search) {
        public Model(String id, String name, int min, int max, List<Integer> durations, String resolution,
                     List<String> ratios, int maxImages, int promptMax, String imageField, String note) {
            this(id, name, min, max, durations, resolution, ratios, maxImages, promptMax, imageField, note, familyOf(id), "", "");
        }

        Model withLive(String status, String note, String search) {
            return new Model(id, name, min, max, durations, resolution, ratios, maxImages, promptMax, imageField, note, family, status, search);
        }
    }

    /** "seedance2.5-720p-mix", "sd-2.5-f2-480", "官转sd2.5Flash-条" → "2.5"; "seedance2.0-933" → "2.0". */
    public static String familyOf(String id) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(?:seedance|sd)[ _-]?(\\d\\.\\d)").matcher(id == null ? "" : id);
        return m.find() ? m.group(1) : "";
    }

    static final List<String> SIX = List.of("16:9", "9:16", "4:3", "3:4", "1:1", "21:9");
    static final List<String> THREE = List.of("16:9", "9:16", "1:1");
    static final List<String> FOUR = List.of("16:9", "9:16", "1:1", "21:9");

    public static final List<Model> MODELS = List.of(
            new Model("seedance2.0-933-c5-fast", "Seedance 2.0 C5 Fast", 4, 15, null, "720p", SIX, 9, 8000, "images", "2.8 元/条"),
            new Model("seedance2.0-933-c8-full", "Seedance 2.0 C8 Full", 4, 15, null, "720p", SIX, 9, 8000, "images", "4.3 元/条"),
            new Model("seedance2.0-933-c4-mini", "Seedance 2.0 C4 Mini", 4, 15, null, "720p", THREE, 9, 0, "images", "2 元/条 · nhận người thật"),
            new Model("seedance2.0-933", "Seedance 2.0 (933)", 10, 15, List.of(10, 15), "720p", SIX, 9, 0, "images", "5 元/条 · nhận người thật"),
            new Model("seedance2.0-933-economy", "Seedance 2.0 Economy", 15, 15, List.of(15), "720p",
                    List.of("16:9", "9:16", "1:1", "4:3", "3:4"), 9, 0, "images", "5 元/条 · 15s · nhận người thật"),
            new Model("seedance2.0-fast-720p", "Seedance 2.0 Fast 720p", 4, 15, null, "720p", SIX, 30, 5000, "images", "1.5 元/条 · mặt người gốc"),
            new Model("seedance2.0满血-720p", "Seedance 2.0 Full 720p", 4, 15, null, "720p", SIX, 30, 0, "images", "3.5 元/条 · mặt người gốc"),
            new Model("sd_2.0_mini_special", "Seedance 2.0 Mini Special", 4, 15, null, "720p", THREE, 9, 5000, "image_urls", "0.15 元/秒"),
            new Model("seedance2.5-flash-720p", "Seedance 2.5 Flash 720p", 4, 30, null, "720p", SIX, 10, 0, "images", "thay seedance2.5-flash (đã gỡ) · mặt người gốc"),
            new Model("sd2.5-720p-full", "Seedance 2.5 Full 720p", 5, 30, null, "720p", THREE, 30, 0, "images", "6.3 元/条"),
            new Model("seedance2.5-301010-full", "Seedance 2.5 301010 Full", 5, 30, null, "720p", SIX, 30, 45000, "images", "6.5 元/条"));

    public static final String DEFAULT_MODEL = "seedance2.0-933-c5-fast";

    // ---------- model ảnh 888API (tạo ảnh tham chiếu) ----------

    /** Mã model ảnh 888API trong ô "Tạo ảnh tham chiếu" của dự án: "888:" + model_name (phân biệt với Seedream của BytePlus). */
    public static final String IMAGE_PREFIX = "888:";

    /** Model ảnh 888API cho ảnh tham chiếu (bảng giá 888api.xin 07/12/2026). maxRefs = số ảnh tham chiếu tối đa. */
    public static final List<ark.integration.byteplus.Models.ImageModel> IMAGE_MODELS = List.of(
            Api888ModelSpecs.img("gpt-image-2", "888API · GPT Image 2 (ChatGPT) – 0.05 元/ảnh", List.of("2K", "4K"), "2K", 14),
            Api888ModelSpecs.img("gpt-image-2-1k", "888API · GPT Image 2 1K (ChatGPT) – 0.04 元/ảnh", List.of("1K"), "1K", 14),
            Api888ModelSpecs.img("gpt-image-2.6", "888API · GPT Image 2.6 (ChatGPT) – 0.036 元/ảnh", List.of("1K"), "1K", 10),
            Api888ModelSpecs.img("gpt-image-2.6-4k", "888API · GPT Image 2.6 4K (ChatGPT) – 0.096 元/ảnh", List.of("4K"), "4K", 10),
            Api888ModelSpecs.img("gpt-image-2.5-4k", "888API · GPT Image 2.5 4K (ChatGPT) – 0.09 元/ảnh", List.of("4K"), "4K", 10),
            Api888ModelSpecs.img("seedream-5.5", "888API · Seedream 5.5 – 0.08 元/ảnh", List.of("2K"), "2K", 10),
            Api888ModelSpecs.img("gemini-3-pro-image-preview", "888API · Gemini 3 Pro Image – 0.12 元/ảnh", List.of("1K", "2K", "4K"), "2K", 10),
            Api888ModelSpecs.img("gemini-3.1-flash-image-preview", "888API · Gemini 3.1 Flash Image – 0.10 元/ảnh", List.of("1K", "2K", "4K"), "2K", 10));


    /** Model ảnh lấy từ bảng giá trực tiếp (rỗng = chưa lấy được → IMAGE_MODELS). */
    private static volatile List<ark.integration.byteplus.Models.ImageModel> liveImages = List.of();

    /**
     * Model ảnh cho ô chọn: model ảnh đang bán trong bảng giá 888API (tự có model mới như GPT Image 2.6 Flare / Sunburst,
     * Nano Banana 3 – không phải cập nhật app), rồi các model cũ đã gỡ (để dự án cũ vẫn thấy). Lỗi mạng → bản cũ / IMAGE_MODELS.
     */
    public List<ark.integration.byteplus.Models.ImageModel> imageModels(boolean fresh) {
        try {
            models(fresh);
        } catch (Exception ignored) {
            // dùng bản cũ
        }
        return imageModels();
    }

    /** Danh sách model ảnh đang có (không gọi mạng). */
    public static List<ark.integration.byteplus.Models.ImageModel> imageModels() {
        List<ark.integration.byteplus.Models.ImageModel> l = liveImages;
        return l.isEmpty() ? IMAGE_MODELS : l;
    }

    /**
     * Model ảnh theo mã "888:…": trong danh sách, không có (vd vừa mở app, chưa lấy bảng giá) → model chung
     * (1K / 2K / 4K, 10 ảnh tham chiếu) thay vì đổi sang Seedream của BytePlus.
     */
    public static ark.integration.byteplus.Models.ImageModel imageModel(String id) {
        if (!isImageModel(id)) return null;
        for (var m : imageModels()) if (m.id().equals(id)) return m;
        for (var m : IMAGE_MODELS) if (m.id().equals(id)) return m;
        String raw = id.substring(IMAGE_PREFIX.length());
        return raw.isBlank() ? null : Api888ModelSpecs.img(raw, "888API · " + raw, List.of("1K", "2K", "4K"), "2K", 10);
    }


    public static boolean isImageModel(String id) {
        return id != null && id.startsWith(IMAGE_PREFIX);
    }

    /** Kích thước WxH model nhận theo tỉ lệ + mức (specs.sizes của bảng giá; không có thì bảng dự phòng 16:9, cuối cùng null = để máy chủ chọn). */
    public String imageSize(String modelId, String ratio, String level) {
        String id = modelId.startsWith(IMAGE_PREFIX) ? modelId.substring(IMAGE_PREFIX.length()) : modelId;
        try {
            models(false); // nạp / làm mới bảng giá (lưu tạm 10 phút)
        } catch (Exception ignored) {
            // dùng bảng dự phòng
        }
        return Api888ModelSpecs.sizeFrom(livePricing, id, ratio, level);
    }


    /** Ảnh tham chiếu lớn hơn chừng này byte được gửi bản JPEG thu nhỏ (cạnh dài tối đa UPLOAD_MAX_SIDE). */
    static final long UPLOAD_MAX_BYTES = 1_000_000;
    static final int UPLOAD_MAX_SIDE = 2048;

    /**
     * Bản gửi lên 888API của một ảnh tham chiếu (21/12/2026): ảnh góc quay PAM gửi kèm 4 ảnh, góc chính / phụ PNG 2–3 MB
     * mỗi ảnh → mỗi lệnh gọi tải lên ~10 MB, nhân với số ảnh chạy song song. Ảnh nhỏ (sơ đồ máy) gửi nguyên; ảnh lớn
     * gửi JPEG chất lượng 0.92, cạnh dài ≤ 2048 px (file tạm, xoá sau khi gọi). Đọc không được thì gửi nguyên.
     */
    public static Path uploadCopy(Path p) throws IOException {
        Path out = null;
        try {
            if (Files.size(p) <= UPLOAD_MAX_BYTES) return p;
            ImageDecode.Decoded d = ImageDecode.read(p, UPLOAD_MAX_SIDE); // giải mã thưa, tối đa vài ảnh cùng lúc (không hết bộ nhớ)
            if (d == null || d.image() == null) return p;
            java.awt.image.BufferedImage src = d.image();
            double k = Math.min(1.0, (double) UPLOAD_MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
            int w = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
            java.awt.image.BufferedImage rgb = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = rgb.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(src, 0, 0, w, h, null);
            g.dispose();
            String base = p.getFileName().toString().replaceAll("\\.[^.]+$", "");
            out = Files.createTempFile("ark888-" + base.replaceAll("[^A-Za-z0-9._@-]", "_") + "-", ".jpg");
            javax.imageio.ImageWriter wr = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
            javax.imageio.ImageWriteParam prm = wr.getDefaultWriteParam();
            prm.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            prm.setCompressionQuality(0.92f);
            try (javax.imageio.stream.ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(out.toFile())) {
                wr.setOutput(ios);
                wr.write(null, new javax.imageio.IIOImage(rgb, null, null), prm);
            } finally {
                wr.dispose();
            }
            if (Files.size(out) >= Files.size(p)) { Files.deleteIfExists(out); return p; }
            return out;
        } catch (IOException e) {
            if (out != null) Files.deleteIfExists(out);
            // hết bộ nhớ: KHÔNG gửi ảnh gốc 2–3 MB (chính là thứ làm 1Route 524 hàng loạt) – báo lỗi để ảnh được thử lại sau
            if (e.getCause() instanceof OutOfMemoryError) throw e;
            log.warn("888API: không thu nhỏ được {} – gửi nguyên ({})", p.getFileName(), e.getMessage());
            return p;
        } catch (RuntimeException e) {
            if (out != null) Files.deleteIfExists(out);
            log.warn("888API: không thu nhỏ được {} – gửi nguyên ({})", p.getFileName(), e.getMessage());
            return p;
        }
    }

    /** Bị 429 liên tục quá thời gian này thì trả lỗi 429 cho hàng đợi (dự án tự nghỉ rồi tạo lại). */
    static final long BUSY_GIVE_UP_MINUTES = 30;
    /** Chờ một task tối đa chừng này (tính cả xếp hàng). */
    static final long TASK_MAX_MINUTES = 90;
    /** Mã lỗi khi task hết hạn trong hàng chờ 888API: chưa tạo ảnh, hàng đợi tự gửi lại (không tính lần thử). */
    public static final String TASK_EXPIRED = "task_expired";

    /** Tổng số ảnh 888API giữ trong hàng cùng lúc = tổng luồng chia cho các tài khoản ({@link Api888Pool}). */
    public int imageCapacity() {
        return pool.capacity();
    }

    /**
     * Tạo một ảnh bằng model ảnh 888API, lưu vào target. Mỗi ảnh lấy một luồng của tài khoản 888API còn trống nhiều nhất
     * ({@link Api888Pool}); tài khoản hết tiền / key sai lúc gửi thì nghỉ và ảnh gửi lại bằng tài khoản khác (chưa tính tiền).
     * Dùng task bất đồng bộ của 888API (888api.xin/docs › 图片异步任务): /v1/images/tasks/edits khi có ảnh tham chiếu,
     * /v1/images/tasks/generations khi không có; hỏi tiến độ mỗi ~10s rồi tải ảnh. Không tự gửi lại khi có thể đã tạo (tính tiền):
     * mất phản hồi lúc gửi thì tìm lại task theo Idempotency-Key. Máy chủ chưa có API bất đồng bộ (404/405) → gọi đồng bộ như cũ.
     */
    public void makeImage(String modelId, String prompt, String ratio, String level, List<Path> refs, Path target,
                          Consumer<String> say) throws IOException, InterruptedException {
        makeImage(modelId, prompt, ratio, level, refs, target, say, ImageJobMemo.NONE);
    }

    public void makeImage(String modelId, String prompt, String ratio, String level, List<Path> refs, Path target,
                          Consumer<String> say, ImageJobMemo memo) throws IOException, InterruptedException {
        String id = modelId.startsWith(IMAGE_PREFIX) ? modelId.substring(IMAGE_PREFIX.length()) : modelId;
        String size = imageSize(modelId, ratio, level);
        String what = "888API " + id + (size == null ? "" : " " + size) + (refs.isEmpty() ? "" : " · " + refs.size() + " ảnh tham chiếu");
        String fp = ImageJobMemo.fingerprint(id, prompt, String.valueOf(size), refs);
        if (imageTasks.resumeImage(memo, fp, what, target, say)) return;
        List<Path> temps = new ArrayList<>();
        try {
            List<Path> send = new ArrayList<>();
            for (Path p : refs) {
                Path small = uploadCopy(p);
                send.add(small);
                if (!small.equals(p)) temps.add(small);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", id);
            body.put("prompt", prompt);
            body.put("n", 1);
            if (size != null) body.put("size", size);
            body.put("response_format", "url");
            while (true) {
                try (Api888Pool.Lease lease = pool.acquire(Api888Pool.Kind.IMAGE, say, what)) {
                    String tag = what + " · " + lease.name();
                    Api888Client c = lease.client();
                    Map<String, Object> receipt;
                    try {
                        receipt = imageTasks.submitTask(lease, c, id, prompt, size, send, body, tag, say, memo, fp);
                    } catch (ark.integration.api888.Api888Exception e) {
                        // hết tiền / key sai lúc gửi: 888API chưa nhận ảnh → tài khoản nghỉ, gửi bằng tài khoản khác
                        if (pool.failed(lease, e) && pool.hasOtherActive(lease.accountId())) {
                            say.accept(tag + " – tài khoản hết tiền / lỗi key, chuyển sang tài khoản 888API khác…");
                            continue;
                        }
                        throw e;
                    }
                    Map<String, Object> res;
                    if (receipt == null) { // máy chủ không có API bất đồng bộ → đồng bộ như cũ
                        say.accept(tag + " – đang tạo ảnh (có thể mất vài phút)…");
                        memo.forget(); // kiểu đồng bộ không có mã / khoá để hỏi lại
                        try {
                            res = send.isEmpty() ? c.generateImage(body) : c.editImage(id, prompt, size, send);
                        } catch (IOException e) {
                            if (!ark.service.access.SubmitUncertain.unclear(e)) throw e;
                            throw ark.service.access.SubmitUncertain.image("888API", e);
                        }
                        if (!Api888Client.hasImage(res)) {
                            ark.integration.SubmitRefused.check("888API", res);
                            throw ark.service.access.SubmitUncertain.image("888API", "trả lời không có ảnh");
                        }
                    } else {
                        String task = Api888Client.taskId(receipt);
                        if (task == null) throw new IOException("888API nhận ảnh nhưng không trả mã task: " + Json.write(receipt));
                        log.info("888API ảnh: task {} ({})", task, tag);
                        memo.remember("888-task", fp, lease.accountId() + "|" + task);
                        res = Api888ImageTasks.waitTaskRemembered(c, task, tag, say, memo);
                    }
                    say.accept("888API đã tạo xong – đang tải ảnh về…");
                    c.saveImage(res, target);
                    memo.forget();
                    return;
                }
            }
        } finally {
            for (Path t : temps) Files.deleteIfExists(t);
        }
    }








    // ---------- danh sách model trực tiếp từ bảng giá 888API ----------

    /** bảng giá đã ghép (lưu tạm 10 phút); rỗng = chưa lấy được → dùng MODELS */
    private static volatile List<Model> live = List.of();
    private static volatile Instant liveAt = Instant.EPOCH;
    /** bảng giá gốc lần lấy gần nhất (kích thước ảnh theo tỉ lệ cho model ảnh) */
    private static volatile Map<String, Object> livePricing = Map.of();

    /**
     * Danh sách model video cho ô chọn: model đang có trong bảng giá công khai 888API (không cần key) trước, rồi các model
     * cũ trong MODELS không còn trong bảng giá (đánh dấu OFF, để dự án cũ vẫn thấy model của mình). Model đã có trong MODELS
     * giữ đúng giới hạn đã kiểm (thời lượng, trường ảnh, số ký tự prompt); model mới lấy giới hạn từ specs của bảng giá.
     * Lỗi mạng: dùng bản cũ, chưa có bản nào thì trả MODELS.
     */
    public List<Model> models(boolean fresh) {
        if (!fresh && !live.isEmpty() && liveAt.isAfter(Instant.now().minus(Duration.ofMinutes(10)))) return live;
        // Lấy lỗi gần đây thì không gọi lại ngay (25/12/2026: trước đây 888API chậm thì MỖI ảnh của 50 luồng đều gọi bảng giá, chờ tới 30s)
        if (!fresh && failedAt.isAfter(Instant.now().minus(Duration.ofMinutes(2)))) return live.isEmpty() ? MODELS : live;
        synchronized (PRICING_LOCK) { // một lượt gọi bảng giá mỗi lúc; luồng khác chờ rồi dùng kết quả vừa lấy
            if (!fresh && !live.isEmpty() && liveAt.isAfter(Instant.now().minus(Duration.ofMinutes(10)))) return live;
            if (!fresh && failedAt.isAfter(Instant.now().minus(Duration.ofMinutes(2)))) return live.isEmpty() ? MODELS : live;
            return fetchModels();
        }
    }

    private static final Object PRICING_LOCK = new Object();
    private static volatile Instant failedAt = Instant.EPOCH;

    private List<Model> fetchModels() {
        try {
            Map<String, Object> pricing = new Api888Client(config.api888BaseUrl(), "").pricing();
            List<Model> list = Api888ModelSpecs.mergeLive(pricing);
            if (!list.isEmpty()) {
                livePricing = pricing;
                List<ark.integration.byteplus.Models.ImageModel> imgs = Api888ModelSpecs.mergeLiveImages(pricing);
                if (!imgs.isEmpty()) liveImages = imgs;
                live = list;
                liveAt = Instant.now();
            }
        } catch (Exception e) {
            failedAt = Instant.now();
            log.warn("888API: không lấy được bảng giá – {}", e.getMessage());
        }
        return live.isEmpty() ? MODELS : live;
    }






    /** Model trong danh sách (bảng giá trực tiếp, rồi MODELS), hoặc model tự nhập (giới hạn chung: 4–15s, 6 tỉ lệ, 9 ảnh, trường images). */
    public static Model model(String id) {
        String m = id == null || id.isBlank() ? DEFAULT_MODEL : id.trim();
        java.util.Optional<Model> l = live.stream().filter(x -> x.id().equals(m)).findFirst();
        if (l.isPresent()) return l.get();
        return MODELS.stream().filter(x -> x.id().equals(m)).findFirst()
                .orElse(new Model(m, m, 4, 15, null, "720p", SIX, 9, 0, "images", "model tự nhập"));
    }

    /** Thời lượng clip → giá trị model nhận: mức cố định nhỏ nhất ≥ clip (không có thì lớn nhất), hoặc kẹp trong [min, max]. */
    public static int seconds(Model m, int clip) {
        if (m.durations() != null && !m.durations().isEmpty()) {
            for (int s : m.durations()) if (s >= clip) return s;
            return m.durations().get(m.durations().size() - 1);
        }
        return Math.max(m.min(), Math.min(m.max(), clip));
    }

    private final Config config;
    final Api888Pool pool;
    private final Api888Accounts accounts;
    final AssetLibraryService assetLibrary;
    private final FileLibraryService fileLibrary;

    // các phần tách riêng (25/12/2026)
    private final Api888ImageHosts hosts = new Api888ImageHosts(this);
    private final Api888ImageTasks imageTasks = new Api888ImageTasks(this);
    private final Api888ModelSpecs specs = new Api888ModelSpecs(this);

    public boolean configured() {
        return pool.configured();
    }

    /** Client của một tài khoản đang chạy được (xem model, bảng giá, số dư) – tạo ảnh / video thì lấy lượt qua {@link Api888Pool}. */
    public Api888Client client() {
        return pool.anyClient();
    }

    public void save(String key, String imageHost) throws IOException {
        if (key != null && !key.isBlank() && !key.contains("…")) {
            config.setApi888Key(key.trim());
            accounts.add(null, key.trim()); // giao diện cũ (1 key) → thành / cập nhật một tài khoản trong danh sách
            pool.changed();
        }
        if (imageHost != null) {
            if (!imageHost.equals("TOS") && !imageHost.equals("LITTERBOX")) throw new IllegalArgumentException("Nơi để ảnh không hợp lệ");
            config.setApi888ImageHost(imageHost);
        }
        config.save();
        urls.clear();
    }

    public void clear() throws IOException {
        String old = config.api888Key();
        for (Api888Accounts.Account a : accounts.all()) if (a.key.equals(old)) accounts.remove(a.id); // key nhập ở thẻ cũ
        pool.changed();
        config.setApi888Key("");
        config.save();
    }

    /** Số dư + các model video key nhìn thấy (để trang Cài đặt kiểm tra key). */
    public Map<String, Object> status() throws IOException, InterruptedException {
        Api888Client c = client();
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> b = c.balance();
        Object d = Json.path(b, "data");
        out.put("currency", Json.str(d, "currency"));
        out.put("balance", Json.path(d, "available_balance") != null ? Json.path(d, "available_balance") : Json.path(d, "wallet_balance"));
        out.put("keyRemaining", Json.path(d, "key_remaining"));
        out.put("keyUnlimited", Json.path(d, "key_unlimited"));
        try {
            List<String> ids = new ArrayList<>();
            for (Object m : Json.list(c.models(), "data")) {
                String id = Json.str(m, "id");
                if (id != null) ids.add(id);
            }
            out.put("models", ids);
        } catch (Exception e) {
            out.put("models", List.of());
        }
        out.put("imageHost", config.api888ImageHost());
        return out;
    }

    // ---------- link ảnh tham chiếu ----------

    /** host = tên chỗ để ảnh lúc tải lên (Litterbox / tmpfile.link / pomf2.lain.la / uguu.se / TOS – như Fallback.name). */
    private record HostedUrl(String url, Instant expires, String host) {}

    /** fileId|host → link đã tải lên (dùng lại cho các clip khác của dự án khi còn trên 12 giờ). */
    private final Map<String, HostedUrl> urls = new ConcurrentHashMap<>();
    private final Map<Long, Object> uploadLocks = new ConcurrentHashMap<>();

    /**
     * Bỏ link đã tải lên của ảnh này (888API không đọc được) → lần gửi sau tải lại, lấy link mới. Chỗ để ảnh hỏng lấy đúng link
     * của dự án vừa gửi (khoá theo ảnh như imageUrl, không lẫn link của dự án khác / link vừa tải lại).
     */
    public void forgetUrl(Long fileId, String projectFolder) {
        synchronized (uploadLocks.computeIfAbsent(fileId, k -> new Object())) {
            HostedUrl used = urls.get(fileId + "|" + config.api888ImageHost() + "|" + projectFolder);
            String bad = used == null ? null : used.host();
            urls.keySet().removeIf(k -> k.startsWith(fileId + "|"));
            unreadable.compute(fileId, (k, old) -> {
                boolean fresh = old != null && old.at().isAfter(Instant.now().minus(UNREADABLE_TTL));
                return new Unreadable(fresh ? old.count() + 1 : 1, bad != null ? bad : fresh ? old.badHost() : null, Instant.now());
            });
        }
    }

    private record Unreadable(int count, String badHost, Instant at) {}

    /** Quá thời gian này không hỏng thêm → coi như link của ảnh đọc được lại, lần sau đi đường thường (Litterbox trước). */
    static final Duration UNREADABLE_TTL = Duration.ofHours(6);

    /**
     * fileId → số lần 888API không đọc được link của ảnh này (+ chỗ để ảnh vừa hỏng). Lần tải lại sau bắt đầu từ chỗ để ảnh kế tiếp
     * (Litterbox → tmpfile.link → lain.la → uguu.se → TOS), chỗ vừa hỏng xếp cuối (10/12/2026, IDEA 40: 7/10 clip lỗi vì 3 lần đều là link Litterbox).
     */
    private final Map<Long, Unreadable> unreadable = new ConcurrentHashMap<>();

    public String imageHost() {
        return config.api888ImageHost();
    }

    /** Link HTTPS cho ảnh của dự án (thư mục tạm theo folder dự án), tải lên một lần dù nhiều clip cùng dùng. */
    public String imageUrl(GeneratedFile f, String projectFolder, Consumer<String> say) throws Exception {
        String host = config.api888ImageHost();
        String cacheKey = f.getId() + "|" + host + "|" + projectFolder;
        synchronized (uploadLocks.computeIfAbsent(f.getId(), k -> new Object())) {
            HostedUrl h = urls.get(cacheKey);
            if (h != null && h.expires().isAfter(Instant.now().plus(Duration.ofHours(12)))) return h.url();
            // link dự phòng (tmpfile.link / lain.la / uguu.se) sống ngắn hơn: dùng lại khi còn trên 1 giờ
            if (h != null && !LITTERBOX.equals(h.host()) && h.expires().isAfter(Instant.now().plus(Duration.ofHours(1)))) return h.url();
            String url;
            Instant expires;
            String hostName;
            Unreadable bad = unreadable.get(f.getId());
            if (bad != null && bad.at().isBefore(Instant.now().minus(UNREADABLE_TTL))) {
                unreadable.remove(f.getId(), bad);
                bad = null;
            }
            int skip = bad == null ? 0 : bad.count();
            if ("LITTERBOX".equals(host) && skip > 0) {
                // 888API vừa không đọc được link của ảnh này: lần này dùng chỗ để ảnh khác
                Path path = fileLibrary.pathOf(f);
                List<Fallback> order = hosts.rotation(skip, f);
                // chỗ vừa hỏng (và Litterbox nếu đang sập) xuống cuối – chỉ dùng khi mọi chỗ khác đều lỗi
                List<String> last = new ArrayList<>();
                if (Instant.now().isBefore(litterboxDownUntil)) last.add(LITTERBOX);
                if (bad.badHost() != null) last.add(bad.badHost());
                order = Api888ImageHosts.demote(order, Fallback::name, last);
                StringBuilder errs = new StringBuilder("888API không đọc được link cũ");
                url = null;
                expires = null;
                hostName = null;
                for (Fallback fb : order) {
                    say.accept(errs + " → tải " + f.getName() + " lên " + fb.name() + "…");
                    try {
                        url = fb.upload().apply(path);
                        expires = Instant.now().plus(fb.life());
                        hostName = fb.name();
                        break;
                    } catch (InterruptedException ie) {
                        throw ie; // người dùng bấm Dừng → huỷ luôn, không tải tiếp chỗ khác rồi gửi clip (tốn credit)
                    } catch (Exception e2) {
                        errs.append("; ").append(fb.name()).append(": ").append(e2.getMessage());
                    }
                }
                if (url == null) throw new IOException("Không chỗ để ảnh tạm nào nhận ảnh – " + errs);
                urls.put(cacheKey, new HostedUrl(url, expires, hostName));
                return url;
            }
            if ("LITTERBOX".equals(host)) {
                Path path = fileLibrary.pathOf(f);
                String litterErr = null;
                url = null;
                expires = null;
                hostName = null;
                if (Instant.now().isBefore(litterboxDownUntil)) {
                    litterErr = "Litterbox vừa lỗi (" + litterboxDownWhy + ")";
                } else {
                    say.accept("Tải " + f.getName() + " lên Litterbox (link tạm 72 giờ)…");
                    try {
                        url = Api888ImageHosts.litterbox(path);
                        expires = Instant.now().plus(Duration.ofHours(72));
                        hostName = LITTERBOX;
                    } catch (IOException e) {
                        litterErr = e.getMessage();
                        litterboxDownWhy = e.getMessage();
                        litterboxDownUntil = Instant.now().plus(Duration.ofMinutes(10)); // 10 phút tới đi thẳng chỗ dự phòng
                    }
                }
                if (url == null) {
                    // Litterbox hay sập (HTTP 500 / 412 "No file!" / không kết nối được) → lần lượt thử các chỗ tạm dự phòng
                    StringBuilder errs = new StringBuilder(litterErr);
                    for (Fallback fb : FALLBACKS) {
                        say.accept(errs + " → thử " + fb.name() + "…");
                        try {
                            url = fb.upload().apply(path);
                            expires = Instant.now().plus(fb.life());
                            hostName = fb.name();
                            break;
                        } catch (IOException e2) {
                            errs.append("; ").append(e2.getMessage());
                        }
                    }
                    if (url == null) {
                        throw new IOException("Không chỗ để ảnh tạm nào nhận ảnh – " + errs
                                + " – thử lại sau, hoặc đổi “Nơi để ảnh” sang TOS ở Cài đặt › 888API");
                    }
                }
            } else {
                String folder = projectFolder == null || projectFolder.isBlank() ? "khac" : projectFolder.replaceAll("[^A-Za-z0-9._-]", "_");
                url = assetLibrary.tosUrl(f, "ark-studio/888/" + folder, Duration.ofHours(48), say);
                expires = Instant.now().plus(Duration.ofHours(48));
                hostName = "TOS";
            }
            urls.put(cacheKey, new HostedUrl(url, expires, hostName));
            return url;
        }
    }

    private static final String UA = "ArkStudio/1.0";
    static final String LITTERBOX = "Litterbox";

    /** Litterbox vừa sập → tới thời điểm này tải thẳng lên chỗ dự phòng, không chờ thử lại Litterbox cho từng ảnh. */
    private volatile Instant litterboxDownUntil = Instant.EPOCH;
    private volatile String litterboxDownWhy = "";


    @FunctionalInterface
    interface Upload { String apply(Path p) throws IOException, InterruptedException; }

    record Fallback(String name, Upload upload, Duration life) {}

    /** Chỗ tạm dự phòng khi Litterbox lỗi, theo thứ tự ưu tiên (thời hạn tính bảo thủ). */
    static final List<Fallback> FALLBACKS = List.of(
            new Fallback("tmpfile.link", Api888ImageHosts::tmpfile, Duration.ofHours(48)), // trang ghi giữ 7 ngày
            new Fallback("pomf2.lain.la", Api888ImageHosts::lain, Duration.ofHours(3)),
            new Fallback("uguu.se", Api888ImageHosts::uguu, Duration.ofHours(3)));











    /** Nội dung lỗi gọn: trang HTML → chỉ lấy <title>; chữ thường → tối đa 150 ký tự. */
    static String shortBody(String text) {
        if (text == null) return "";
        java.util.regex.Matcher t = java.util.regex.Pattern.compile("(?is)<title>(.*?)</title>").matcher(text);
        if (t.find()) return t.group(1).replaceAll("\\s+", " ").trim();
        if (text.startsWith("<")) return "";
        String one = text.replaceAll("\\s+", " ").trim();
        return one.length() > 150 ? one.substring(0, 150) + "…" : one;
    }

    /** Thân multipart/form-data đơn giản (trường chữ + file). */
    static final class Multipart {
        private final String boundary = "----ark" + UUID.randomUUID().toString().replace("-", "");
        private final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();

        Multipart field(String name, String value) {
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
            return this;
        }

        Multipart file(String name, String filename, byte[] data) {
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: " + contentType(filename) + "\r\n\r\n");
            out.writeBytes(data);
            write("\r\n");
            return this;
        }

        /** Khai đúng kiểu ảnh: tmpfile.link trả link theo kiểu đã khai, octet-stream thì bên đọc link có thể không coi là ảnh. */
        static String contentType(String filename) {
            String n = filename.toLowerCase(java.util.Locale.ROOT);
            if (n.endsWith(".png")) return "image/png";
            if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
            if (n.endsWith(".webp")) return "image/webp";
            return "application/octet-stream";
        }

        HttpResponse<String> post(String url) throws IOException, InterruptedException {
            write("--" + boundary + "--\r\n");
            // HTTP/1.1: qua HTTP/2 pomf2.lain.la không trả lời / ngắt kết nối (GOAWAY), mỗi ảnh treo vài phút (28/12/2026)
            HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(20)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMinutes(3))
                    .header("User-Agent", UA)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
            return http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }

        private void write(String s) {
            out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Lý do chưa chạy được 888API (null = sẵn sàng). */
    /**
     * Kiểm tra nơi để ảnh của 888API ngay bây giờ (TOS: thử bucket thật). ok=false kèm lý do + cách sửa.
     */
    public Map<String, Object> checkImageHost() {
        return checkImageHost(false);
    }

    public Map<String, Object> checkImageHost(boolean fresh) {
        String host = config.api888ImageHost();
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("host", host);
        String why = null;
        if ("TOS".equals(host)) {
            String tos = assetLibrary.probeTos(fresh);
            if (tos != null) why = "888API cần link ảnh mà " + lower(tos) + " – hoặc đổi “Nơi để ảnh” sang Litterbox ở Cài đặt › 888API (link công khai, tự xoá sau 72 giờ)";
        }
        out.put("ok", why == null);
        if (why != null) out.put("message", why);
        return out;
    }

    /** Chạy dự án 888API: báo lỗi nơi để ảnh trước khi gửi clip (không để tới lúc chạy rồi mới dừng dự án). */
    public void requireImageHost() {
        Map<String, Object> r = checkImageHost();
        if (!Boolean.TRUE.equals(r.get("ok"))) throw new IllegalStateException(String.valueOf(r.get("message")));
    }

    private static String lower(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    public String notReady() {
        if (!configured()) return "Chưa nhập API key 888API – vào Cài đặt › 888API";
        if ("TOS".equals(config.api888ImageHost())) {
            if (!assetLibrary.hasKeys()) {
                return "888API cần link ảnh: nhập AK/SK BytePlus (Cài đặt) để app tải ảnh lên TOS, hoặc chọn nơi để ảnh “Litterbox” trong Cài đặt › 888API";
            }
            String tos = assetLibrary.tosUnavailable();
            if (tos != null) return "888API cần link ảnh mà " + lower(tos) + " – hoặc đổi “Nơi để ảnh” sang Litterbox ở Cài đặt › 888API (link công khai, tự xoá sau 72 giờ)";
        }
        return null;
    }
}
