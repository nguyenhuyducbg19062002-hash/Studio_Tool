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
            img("gpt-image-2", "888API · GPT Image 2 (ChatGPT) – 0.05 元/ảnh", List.of("2K", "4K"), "2K", 14),
            img("gpt-image-2-1k", "888API · GPT Image 2 1K (ChatGPT) – 0.04 元/ảnh", List.of("1K"), "1K", 14),
            img("gpt-image-2.6", "888API · GPT Image 2.6 (ChatGPT) – 0.036 元/ảnh", List.of("1K"), "1K", 10),
            img("gpt-image-2.6-4k", "888API · GPT Image 2.6 4K (ChatGPT) – 0.096 元/ảnh", List.of("4K"), "4K", 10),
            img("gpt-image-2.5-4k", "888API · GPT Image 2.5 4K (ChatGPT) – 0.09 元/ảnh", List.of("4K"), "4K", 10),
            img("seedream-5.5", "888API · Seedream 5.5 – 0.08 元/ảnh", List.of("2K"), "2K", 10),
            img("gemini-3-pro-image-preview", "888API · Gemini 3 Pro Image – 0.12 元/ảnh", List.of("1K", "2K", "4K"), "2K", 10),
            img("gemini-3.1-flash-image-preview", "888API · Gemini 3.1 Flash Image – 0.10 元/ảnh", List.of("1K", "2K", "4K"), "2K", 10));

    private static ark.integration.byteplus.Models.ImageModel img(String id, String name, List<String> sizes, String def, int maxRefs) {
        return new ark.integration.byteplus.Models.ImageModel(IMAGE_PREFIX + id, name, sizes, def, false, maxRefs, false);
    }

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
        return raw.isBlank() ? null : img(raw, "888API · " + raw, List.of("1K", "2K", "4K"), "2K", 10);
    }

    /** Bảng giá → model ảnh (specs.type = image). Bỏ model trả ảnh ghép 4 ô (Midjourney) – không dùng làm ảnh tham chiếu được. */
    static List<ark.integration.byteplus.Models.ImageModel> mergeLiveImages(Map<String, Object> pricing) {
        Map<String, ark.integration.byteplus.Models.ImageModel> known = new LinkedHashMap<>();
        for (var m : IMAGE_MODELS) known.put(m.id(), m);
        List<ark.integration.byteplus.Models.ImageModel> on = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Object o : Json.list(pricing, "data")) {
            String id = Json.str(o, "model_name");
            Object specs = Json.path(o, "specs");
            if (id == null || id.isBlank() || !"image".equals(typeOf(o)) || Json.path(specs, "output_layout") != null
                    || !seen.add(IMAGE_PREFIX + id)) continue;
            var k = known.get(IMAGE_PREFIX + id);
            if (k != null) {
                on.add(k);
                continue;
            }
            List<String> sizes = new ArrayList<>();
            for (Object r : Json.list(specs, "resolutions")) if (r != null && !r.toString().isBlank()) sizes.add(r.toString());
            if (sizes.isEmpty() && Json.path(specs, "sizes") instanceof Map<?, ?> byRatio && !byRatio.isEmpty()
                    && byRatio.values().iterator().next() instanceof Map<?, ?> lv) {
                for (Object x : lv.keySet()) sizes.add(x.toString());
            }
            if (sizes.isEmpty()) sizes.add("auto");
            String def = sizes.contains("2K") ? "2K" : sizes.get(0);
            Object max = Json.path(specs, "max_images");
            int maxRefs = max instanceof Number n && n.intValue() > 0 ? n.intValue() : 10;
            Object price = Json.path(o, "model_price");
            String p = price instanceof Number n ? " – " + java.math.BigDecimal.valueOf(n.doubleValue()).stripTrailingZeros().toPlainString() + " 元/ảnh" : "";
            String tags = String.valueOf(Json.str(o, "tags")).toLowerCase(java.util.Locale.ROOT) + " " + id.toLowerCase(java.util.Locale.ROOT);
            String brand = tags.contains("gpt") ? " (ChatGPT)" : tags.contains("banana") || tags.contains("gemini") ? " (Google)" : "";
            on.add(img(id, "888API · " + id + brand + p, sizes, def, maxRefs));
        }
        if (on.isEmpty()) return List.of();
        // dễ tìm: model đã kiểm trước (đúng thứ tự cũ), rồi ChatGPT, Google (Banana / Gemini), còn lại; cùng nhóm theo tên
        List<String> order = new ArrayList<>(known.keySet());
        java.util.function.ToIntFunction<ark.integration.byteplus.Models.ImageModel> group = m -> {
            int i = order.indexOf(m.id());
            if (i >= 0) return i - 1000;
            String n = m.name().toLowerCase(java.util.Locale.ROOT);
            return n.contains("(chatgpt)") ? 0 : n.contains("(google)") ? 1 : 2;
        };
        on.sort(java.util.Comparator.comparingInt(group).thenComparing(m -> m.id().toLowerCase(java.util.Locale.ROOT)));
        List<ark.integration.byteplus.Models.ImageModel> out = new ArrayList<>(on);
        for (var k : IMAGE_MODELS) {
            if (!seen.contains(k.id())) {
                out.add(new ark.integration.byteplus.Models.ImageModel(k.id(), k.name() + " · OFF (không còn trong bảng giá)", k.sizes(),
                        k.defaultSize(), k.sequential(), k.maxRefs(), k.outputFormat()));
            }
        }
        return out;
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
        return sizeFrom(livePricing, id, ratio, level);
    }

    static String sizeFrom(Map<String, Object> pricing, String id, String ratio, String level) {
        Object specs = null;
        for (Object o : Json.list(pricing, "data")) if (id.equals(Json.str(o, "model_name"))) specs = Json.path(o, "specs");
        Object byRatio = Json.path(Json.path(specs, "sizes"), ratio);
        if (byRatio instanceof Map<?, ?> m && !m.isEmpty()) {
            Object v = m.get(level);
            if (v == null) v = m.values().iterator().next();
            return v.toString();
        }
        // 19/12/2026: model chỉ ghi tỉ lệ (specs.ratios, không có sizes: C3-nanobanana, MF-NanoBanana, image2.5-pro, seedream…)
        // nhận size dạng "16:9" (888api.xin/docs: "size 默认 1:1，可选 1:1、16:9…"). Trước đây gửi trống → ảnh vuông 1024x1024.
        if (Json.list(specs, "ratios").stream().anyMatch(r -> ratio.equals(String.valueOf(r)))) return ratio;
        if (specs == null && (id.startsWith("C3-") || id.startsWith("MF-"))) return ratio; // chưa lấy được bảng giá
        if (!"16:9".equals(ratio)) return null;
        return switch (id + "|" + level) {
            case "gpt-image-2|2K" -> "2048x1152";
            case "gpt-image-2-1k|1K" -> "1536x864";
            case "gpt-image-2.6|1K" -> "1672x941";
            case "seedream-5.5|2K" -> "2560x1440";
            default -> level.equals("4K") ? "3840x2160" : null;
        };
    }

    /** Ảnh tham chiếu lớn hơn chừng này byte được gửi bản JPEG thu nhỏ (cạnh dài tối đa UPLOAD_MAX_SIDE). */
    static final long UPLOAD_MAX_BYTES = 1_000_000;
    static final int UPLOAD_MAX_SIDE = 2048;

    /**
     * Bản gửi lên 888API của một ảnh tham chiếu (21/12/2026): ảnh góc quay PAM gửi kèm 4 ảnh, góc chính / phụ PNG 2–3 MB
     * mỗi ảnh → mỗi lệnh gọi tải lên ~10 MB, nhân với số ảnh chạy song song. Ảnh nhỏ (sơ đồ máy) gửi nguyên; ảnh lớn
     * gửi JPEG chất lượng 0.92, cạnh dài ≤ 2048 px (file tạm, xoá sau khi gọi). Đọc không được thì gửi nguyên.
     */
    public static Path uploadCopy(Path p) {
        try {
            if (Files.size(p) <= UPLOAD_MAX_BYTES) return p;
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(p.toFile());
            if (src == null) return p;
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
            Path out = Files.createTempFile("ark888-" + base.replaceAll("[^A-Za-z0-9._@-]", "_") + "-", ".jpg");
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
        } catch (Exception | Error e) {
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
        if (resumeImage(memo, fp, what, target, say)) return;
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
                        receipt = submitTask(lease, c, id, prompt, size, send, body, tag, say, memo, fp);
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
                        res = send.isEmpty() ? c.generateImage(body) : c.editImage(id, prompt, size, send);
                    } else {
                        String task = Api888Client.taskId(receipt);
                        if (task == null) throw new IOException("888API nhận ảnh nhưng không trả mã task: " + Json.write(receipt));
                        log.info("888API ảnh: task {} ({})", task, tag);
                        memo.remember("888-task", fp, lease.accountId() + "|" + task);
                        res = waitTaskRemembered(c, task, tag, say, memo);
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

    /**
     * Lần trước đã gửi ảnh này (cùng vân tay) mà chưa lấy được kết quả: theo dõi tiếp task cũ trên đúng tài khoản, hoặc tìm
     * task theo khoá đã gửi. true = đã lưu ảnh xong; false = không có gì để theo dõi → gửi mới.
     */
    private boolean resumeImage(ImageJobMemo memo, String fp, String what, Path target, Consumer<String> say)
            throws IOException, InterruptedException {
        String task = memo.payload("888-task", fp);
        String sentKey = task == null ? memo.payload("888-key", fp) : null;
        String data = task != null ? task : sentKey;
        if (data == null || !data.contains("|")) return false;
        String acct = data.substring(0, data.indexOf('|'));
        String value = data.substring(data.indexOf('|') + 1);
        try (Api888Pool.Lease lease = pool.attach(Api888Pool.Kind.IMAGE, acct)) {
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
    private static Map<String, Object> waitTaskRemembered(Api888Client c, String task, String what, Consumer<String> say, ImageJobMemo memo)
            throws IOException, InterruptedException {
        try {
            return waitTask(c, task, what, say);
        } catch (ark.integration.api888.Api888Exception e) {
            if (e.status() == 422 || TASK_EXPIRED.equals(e.code()) || e.status() == 404) memo.forget();
            throw e;
        }
    }

    /** Gửi task (giãn cách và chờ 429 theo từng tài khoản). null = máy chủ chưa có /v1/images/tasks. */
    private Map<String, Object> submitTask(Api888Pool.Lease lease, Api888Client c, String id, String prompt, String size, List<Path> send,
                                           Map<String, Object> body, String what, Consumer<String> say, ImageJobMemo memo, String fp)
            throws IOException, InterruptedException {
        Instant giveUp = Instant.now().plus(Duration.ofMinutes(BUSY_GIVE_UP_MINUTES));
        int streak = 0;
        for (int attempt = 0; ; attempt++) {
            long wait;
            while ((wait = pool.busyMillis(lease)) > 0) {
                say.accept(what + " – tài khoản 888API đang bận (429), chờ " + (wait + 999) / 1000 + "s rồi gửi…");
                Thread.sleep(Math.min(wait, 5000));
            }
            pool.gap(lease);
            say.accept(what + " – đang gửi…");
            String key = UUID.randomUUID().toString().replace("-", ""); // mỗi lần gửi một khoá mới (429 = máy chủ chưa nhận)
            memo.remember("888-key", fp, lease.accountId() + "|" + key); // mất phản hồi → lần thử sau tìm lại task theo khoá này
            try {
                return send.isEmpty() ? c.submitImageTask(key, body) : c.submitImageEditTask(key, id, prompt, size, send);
            } catch (ark.integration.api888.Api888Exception e) {
                if (e.status() == 429) {
                    int n = ++streak;
                    long secs = e.retryAfterSeconds() != null ? Math.max(5, e.retryAfterSeconds()) : Math.min(300, 15L << Math.min(n - 1, 4));
                    pool.busy(lease, secs + (long) (Math.random() * 5));
                    log.info("888API ảnh ({}): 429 ({}) – tài khoản này chờ {}s", lease.name(), e.getMessage(), secs);
                    if (Instant.now().isAfter(giveUp)) throw e;
                    continue;
                }
                if ((e.status() == 404 || e.status() == 405) && attempt == 0) return null;
                if (e.status() >= 500) {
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

    private static Map<String, Object> findByKey(Api888Client c, String key, Consumer<String> say) throws InterruptedException {
        say.accept("888API: mất phản hồi lúc gửi – đang kiểm tra 888API đã nhận ảnh chưa…");
        for (long w : new long[] {5000, 15000, 30000}) {
            Thread.sleep(w);
            try {
                Map<String, Object> r = c.imageTaskByKey(key);
                if (Api888Client.taskId(r) != null) return r;
            } catch (IOException e) {
                // 404 = chưa nhận; lỗi mạng: thử lại
            }
        }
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
        Instant deadline = start.plus(Duration.ofMinutes(TASK_MAX_MINUTES));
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
                case "expired", "interrupted" -> throw new ark.integration.api888.Api888Exception(503, TASK_EXPIRED,
                        "888API xếp hàng quá lâu, task bị huỷ trước khi chạy (chưa tạo ảnh)", null);
                case "unknown" -> throw new ark.integration.api888.Api888Exception(502, "task_unknown",
                        "888API chưa xác nhận kết quả task " + task + " – kiểm tra lịch sử 888API trước khi tạo lại", null);
                default -> say.accept(what + " – " + ("running".equals(status) ? "đang tạo ảnh" : "đang xếp hàng ở 888API")
                        + " · " + clock + " · task " + shortId);
            }
            if (Instant.now().isAfter(deadline)) {
                throw new IOException("888API quá " + TASK_MAX_MINUTES + " phút chưa xong task " + task + " (trạng thái " + status + ")");
            }
        }
    }

    private static Map<String, Object> taskResult(Api888Client c, String task, long pollMs) throws IOException, InterruptedException {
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
        try {
            Map<String, Object> pricing = new Api888Client(config.api888BaseUrl(), "").pricing();
            List<Model> list = mergeLive(pricing);
            if (!list.isEmpty()) {
                livePricing = pricing;
                List<ark.integration.byteplus.Models.ImageModel> imgs = mergeLiveImages(pricing);
                if (!imgs.isEmpty()) liveImages = imgs;
                live = list;
                liveAt = Instant.now();
            }
        } catch (Exception e) {
            log.warn("888API: không lấy được bảng giá – {}", e.getMessage());
        }
        return live.isEmpty() ? MODELS : live;
    }

    /** Bảng giá /api/pricing → danh sách model video (đang bán trước, model cũ đã gỡ sau). */
    public static List<Model> mergeLive(Map<String, Object> pricing) {
        Map<String, Model> known = new LinkedHashMap<>();
        for (Model m : MODELS) known.put(m.id(), m);
        List<Model> on = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Object o : Json.list(pricing, "data")) {
            String id = Json.str(o, "model_name");
            Object specs = Json.path(o, "specs");
            if (id == null || id.isBlank() || !"video".equals(typeOf(o)) || !seen.add(id)) continue;
            String desc = Json.str(o, "description");
            String search = ((Json.str(o, "tags") == null ? "" : Json.str(o, "tags")) + " " + (desc == null ? "" : desc)).trim();
            String note = liveNote(o, desc);
            Model k = known.get(id);
            on.add(k != null ? k.withLive("LIVE", note, search) : fromSpecs(id, specs, note, search, desc));
        }
        if (on.isEmpty()) return List.of();
        List<Model> out = new ArrayList<>(on);
        for (Model k : MODELS) if (!seen.contains(k.id())) out.add(k.withLive("OFF", "không còn trong bảng giá 888API (gỡ / bảo trì) · " + k.note(), ""));
        return out;
    }

    /**
     * Loại model trong bảng giá: specs.type; 888API có lúc để trống (21/12/2026: kk-muse-10s/30s/60s có trên web nhưng app
     * không thấy) → đoán theo endpoint model hỗ trợ: video-create = video, image-generation / image-create / image-edit = ảnh.
     */
    static String typeOf(Object o) {
        String t = Json.str(Json.path(o, "specs"), "type");
        if (t != null && !t.isBlank()) return t;
        List<String> ep = new ArrayList<>();
        for (Object e : Json.list(o, "supported_endpoint_types")) if (e != null) ep.add(e.toString());
        if (ep.contains("video-create")) return "video";
        if (ep.contains("image-generation") || ep.contains("image-create") || ep.contains("image-edit")) return "image";
        return null;
    }

    /** Model mới (chưa có trong MODELS): giới hạn lấy từ specs (cũ, không mô tả). */
    static Model fromSpecs(String id, Object specs, String note, String search) {
        return fromSpecs(id, specs, note, search, null);
    }

    /**
     * Model mới (chưa có trong MODELS): giới hạn lấy từ specs; specs thiếu thì đọc mô tả của bảng giá
     * ("时长固定 10 秒", "4~15 秒", "最多 4 张参考图", "支持 16:9 / 9:16", "720P").
     */
    static Model fromSpecs(String id, Object specs, String note, String search, String desc) {
        String d = desc == null ? "" : desc;
        List<Integer> secs = new ArrayList<>();
        for (Object x : Json.list(specs, "durations")) if (x instanceof Number n) secs.add(n.intValue());
        if (secs.isEmpty()) {
            java.util.regex.Matcher fix = java.util.regex.Pattern.compile("时长固定\\s*(\\d+)\\s*秒").matcher(d);
            java.util.regex.Matcher rng = java.util.regex.Pattern.compile("(\\d+)\\s*[~\\-–至到]\\s*(\\d+)\\s*秒").matcher(d);
            if (fix.find()) secs.add(Integer.parseInt(fix.group(1)));
            else if (rng.find()) for (int x = Integer.parseInt(rng.group(1)); x <= Integer.parseInt(rng.group(2)) && x <= 120; x++) secs.add(x);
        }
        java.util.Collections.sort(secs);
        int min = secs.isEmpty() ? 4 : secs.get(0), max = secs.isEmpty() ? 15 : secs.get(secs.size() - 1);
        boolean range = secs.isEmpty() || secs.size() == max - min + 1;
        List<String> res = new ArrayList<>();
        for (Object r : Json.list(specs, "resolutions")) if (r != null) res.add(r.toString().toLowerCase(java.util.Locale.ROOT));
        if (res.isEmpty()) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{3,4})[Pp]").matcher(d);
            while (m.find()) res.add(m.group(1) + "p");
        }
        String resolution = res.contains("720p") ? "720p" : res.isEmpty() ? "720p" : res.get(0);
        List<String> ratios = new ArrayList<>();
        for (Object r : Json.list(specs, "ratios")) if (r != null) ratios.add(r.toString());
        if (ratios.isEmpty()) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(1|2|3|4|9|16|21):(1|3|4|9|16)\\b").matcher(d);
            while (m.find()) if (!ratios.contains(m.group())) ratios.add(m.group());
        }
        Object mi = Json.path(specs, "max_images"), mp = Json.path(specs, "max_prompt");
        Integer descImages = null;
        java.util.regex.Matcher im = java.util.regex.Pattern.compile("最多\\s*(\\d+)\\s*张参考图").matcher(d);
        if (im.find()) descImages = Integer.parseInt(im.group(1));
        return new Model(id, id, min, max, range ? null : List.copyOf(secs), resolution, ratios.isEmpty() ? SIX : List.copyOf(ratios),
                mi instanceof Number n ? n.intValue() : descImages != null ? descImages : 9, mp instanceof Number n ? n.intValue() : 0, "images", note,
                familyOf(id), "LIVE", search);
    }

    /** "0.24 元/秒 · mặt người gốc" | "4.5 元/条 · chỉ 3D, không nhận người thật" */
    static String liveNote(Object o, String desc) {
        String d = desc == null ? "" : desc;
        Object price = Json.path(o, "model_price");
        List<String> parts = new ArrayList<>();
        if (price instanceof Number p) {
            String v = java.math.BigDecimal.valueOf(p.doubleValue()).stripTrailingZeros().toPlainString();
            parts.add(v + (d.contains("元/秒") ? " 元/秒" : " 元/条"));
        }
        if ("native".equals(Json.str(Json.path(o, "specs"), "face_support")) || d.contains("不卡脸") || d.contains("原生人脸")) parts.add("mặt người gốc");
        if (d.contains("不支持真人")) parts.add("chỉ 3D, không nhận người thật");
        return String.join(" · ", parts);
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
    private final Api888Pool pool;
    private final Api888Accounts accounts;
    private final AssetLibraryService assetLibrary;
    private final FileLibraryService fileLibrary;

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

    /** host = tên chỗ để ảnh lúc tải lên (Litterbox / pomf2.lain.la / uguu.se / TOS – như Fallback.name). */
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
     * (Litterbox → lain.la → uguu.se → TOS), chỗ vừa hỏng xếp cuối (10/12/2026, IDEA 40: 7/10 clip lỗi vì 3 lần đều là link Litterbox).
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
            // link dự phòng (lain.la / uguu.se) sống ngắn: dùng lại khi còn trên 1 giờ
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
                List<Fallback> order = rotation(skip, f);
                // chỗ vừa hỏng (và Litterbox nếu đang sập) xuống cuối – chỉ dùng khi mọi chỗ khác đều lỗi
                List<String> last = new ArrayList<>();
                if (Instant.now().isBefore(litterboxDownUntil)) last.add(LITTERBOX);
                if (bad.badHost() != null) last.add(bad.badHost());
                order = demote(order, Fallback::name, last);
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
                        url = litterbox(path);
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

    /**
     * Litterbox (litterbox.catbox.moe): ai có link đều xem được, tự xoá sau 72 giờ. Chỉ dùng khi người dùng chọn.
     * Máy chủ hay lỗi tạm (5xx / 412 "No file!") → thử 3 lần, nghỉ 3s rồi 8s.
     */
    static String litterbox(Path p) throws IOException, InterruptedException {
        byte[] file = readImage(p);
        String name = safeName(p);
        IOException last = null;
        for (long w : new long[] {0, 3000, 8000}) {
            if (w > 0) Thread.sleep(w);
            try {
                HttpResponse<String> res = new Multipart()
                        .field("reqtype", "fileupload").field("time", "72h").file("fileToUpload", name, file)
                        .post("https://litterbox.catbox.moe/resources/internals/api.php");
                String text = res.body() == null ? "" : res.body().trim();
                if (res.statusCode() / 100 == 2 && text.startsWith("https://")) return text;
                last = new IOException("Litterbox không nhận ảnh (HTTP " + res.statusCode() + detail(text) + ")");
                int sc = res.statusCode();
                if (sc / 100 == 4 && sc != 412 && sc != 429 && sc != 408) break; // lỗi do yêu cầu – thử lại vô ích
            } catch (IOException e) {
                last = new IOException("Litterbox lỗi mạng: " + e.getMessage(), e);
            }
        }
        throw last;
    }

    @FunctionalInterface
    private interface Upload { String apply(Path p) throws IOException, InterruptedException; }

    private record Fallback(String name, Upload upload, Duration life) {}

    /** Chỗ tạm dự phòng khi Litterbox lỗi, theo thứ tự ưu tiên (thời hạn tính bảo thủ). */
    private static final List<Fallback> FALLBACKS = List.of(
            new Fallback("pomf2.lain.la", Api888Service::lain, Duration.ofHours(3)),
            new Fallback("uguu.se", Api888Service::uguu, Duration.ofHours(3)));

    /**
     * Thứ tự chỗ để ảnh khi 888API đã không đọc được link của ảnh {@code skip} lần: bắt đầu từ chỗ thứ {@code skip} trong vòng
     * Litterbox → lain.la → uguu.se (→ TOS nếu có AK/SK), các chỗ còn lại làm dự phòng.
     */
    List<Fallback> rotation(int skip, GeneratedFile f) {
        List<Fallback> ring = new ArrayList<>();
        ring.add(new Fallback(LITTERBOX, Api888Service::litterbox, Duration.ofHours(72)));
        ring.addAll(FALLBACKS);
        if (assetLibrary.hasKeys()) ring.add(new Fallback("TOS", p -> tosUpload(f), Duration.ofHours(48)));
        return rotate(ring, skip);
    }

    /** Đưa các chỗ có tên trong {@code names} xuống cuối danh sách (giữ thứ tự còn lại). */
    static <T> List<T> demote(List<T> order, java.util.function.Function<T, String> name, List<String> names) {
        List<T> head = new ArrayList<>(), tail = new ArrayList<>();
        for (T fb : order) (names.contains(name.apply(fb)) ? tail : head).add(fb);
        head.addAll(tail);
        return head;
    }

    /** Vòng chỗ để ảnh bắt đầu từ chỗ thứ skip (mod số chỗ). */
    static <T> List<T> rotate(List<T> ring, int skip) {
        List<T> out = new ArrayList<>();
        for (int i = 0; i < ring.size(); i++) out.add(ring.get((skip + i) % ring.size()));
        return out;
    }

    /** Link TOS có chữ ký 48 giờ (TOS chưa bật / lỗi → IOException để thử chỗ kế tiếp). */
    private String tosUpload(GeneratedFile f) throws IOException {
        try {
            return assetLibrary.tosUrl(f, "ark-studio/888/relink", Duration.ofHours(48), s -> { });
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("TOS: " + e.getMessage(), e);
        }
    }

    /** pomf2.lain.la (kiểu pomf): link HTTPS công khai trỏ thẳng tới file ảnh – dự phòng khi Litterbox sập. */
    static String lain(Path p) throws IOException, InterruptedException {
        return pomf(p, "pomf2.lain.la", "https://pomf2.lain.la/upload.php");
    }

    /** uguu.se: dịch vụ tạm miễn phí, link HTTPS công khai tự xoá sau 3 giờ – dự phòng khi Litterbox sập. */
    static String uguu(Path p) throws IOException, InterruptedException {
        return pomf(p, "uguu.se", "https://uguu.se/upload");
    }

    /** Tải lên máy chủ kiểu pomf (trường files[], trả JSON có "url"). */
    private static String pomf(Path p, String label, String endpoint) throws IOException, InterruptedException {
        byte[] file = readImage(p);
        String name = safeName(p);
        IOException last = null;
        for (long w : new long[] {0, 3000}) {
            if (w > 0) Thread.sleep(w);
            try {
                HttpResponse<String> res = new Multipart().file("files[]", name, file).post(endpoint);
                String text = res.body() == null ? "" : res.body().trim();
                if (res.statusCode() / 100 == 2) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"url\"\\s*:\\s*\"(https:[^\"]+)\"").matcher(text);
                    if (m.find()) return m.group(1).replace("\\/", "/");
                }
                last = new IOException(label + " không nhận ảnh (HTTP " + res.statusCode() + detail(text) + ")");
            } catch (IOException e) {
                last = new IOException(label + " lỗi mạng: " + e.getMessage(), e);
            }
        }
        throw last;
    }

    private static byte[] readImage(Path p) throws IOException {
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException(p.getFileName() + " không còn trên máy");
        return Files.readAllBytes(p);
    }

    private static String safeName(Path p) {
        return p.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String detail(String text) {
        String d = shortBody(text);
        return d.isEmpty() ? "" : ": " + d;
    }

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
    private static final class Multipart {
        private final String boundary = "----ark" + UUID.randomUUID().toString().replace("-", "");
        private final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();

        Multipart field(String name, String value) {
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
            return this;
        }

        Multipart file(String name, String filename, byte[] data) {
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: application/octet-stream\r\n\r\n");
            out.writeBytes(data);
            write("\r\n");
            return this;
        }

        HttpResponse<String> post(String url) throws IOException, InterruptedException {
            write("--" + boundary + "--\r\n");
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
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
