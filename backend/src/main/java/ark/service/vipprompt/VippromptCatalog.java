package ark.service.vipprompt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.vipprompt.VippromptClient;
import lombok.extern.slf4j.Slf4j;

/**
 * Danh mục model Vipprompt đọc từ GET /api/relay/groups (công khai). Tài liệu dặn KHÔNG ghi cứng năng lực model
 * (model, giá, độ phân giải, thời lượng, số ảnh thay đổi thường xuyên) → app tải lại mỗi 10 phút, mạng lỗi thì dùng bản đã có.
 * Chỉ lấy nhóm type "video" và "image"; model chữ (Lz-GPT, Lz-Claude…) bỏ qua.
 */
@Slf4j
public final class VippromptCatalog {
    /** Model video. modes = chế độ được dùng theo mức phân giải ("720" → [reference, first_frame, first_last, edit]). */
    public record VideoModel(String id, String group, String billing, List<String> resolutions, List<Integer> durations,
                             List<String> ratios, int maxImages, Map<String, List<String>> modes, Map<String, Object> prices,
                             String price, String desc) {}

    /** Model ảnh. */
    public record ImageModel(String id, List<String> resolutions, List<String> ratios, int maxImages, String price) {}

    /** Mã model ảnh Vipprompt trong ô "Tạo ảnh tham chiếu": "vp:" + mã model của Vipprompt. */
    public static final String IMAGE_PREFIX = "vp:";
    private static final long TTL_MS = 10 * 60_000L;

    private static volatile List<VideoModel> videos = List.of();
    private static volatile List<ImageModel> images = List.of();
    private static volatile long loadedAt;
    private static volatile String lastError;

    private VippromptCatalog() {}

    /** Tải danh mục (force = bỏ qua bộ nhớ 10 phút). Lỗi mạng → giữ bản cũ, ghi lastError. */
    public static synchronized void load(boolean force) {
        if (!force && System.currentTimeMillis() - loadedAt < TTL_MS && !videos.isEmpty()) return;
        try {
            Map<String, Object> root = new VippromptClient(VippromptClient.BASE, "").catalog();
            parse(root);
            loadedAt = System.currentTimeMillis();
            lastError = null;
        } catch (Exception e) {
            lastError = e.getMessage();
            log.info("Vipprompt: không tải được danh mục model ({}) – dùng bản đang có ({} model video)", e.getMessage(), videos.size());
        }
    }

    /** Đọc JSON /api/relay/groups (tách riêng để test). */
    static void parse(Map<String, Object> root) {
        Map<String, VideoModel> v = new LinkedHashMap<>();
        Map<String, ImageModel> im = new LinkedHashMap<>();
        for (Object g : Json.list(root, "groups")) {
            String type = Json.str(g, "type");
            String group = Json.str(g, "name");
            for (Object m : Json.list(g, "models")) {
                String id = Json.str(m, "id");
                if (id == null || id.isBlank()) continue;
                if ("video".equals(type) && !v.containsKey(id)) v.put(id, video(id, group, m));
                else if ("image".equals(type) && !im.containsKey(id)) im.put(id, image(id, m));
            }
        }
        if (v.isEmpty()) throw new IllegalStateException("danh mục Vipprompt không có model video nào");
        videos = List.copyOf(v.values());
        images = List.copyOf(im.values());
        loadedAt = System.currentTimeMillis();
    }

    @SuppressWarnings("unchecked")
    private static VideoModel video(String id, String group, Object m) {
        String billing = String.valueOf(Json.str(m, "billingMode"));
        List<String> res = strings(Json.list(m, "resolutions"));
        res.sort((a, b) -> Integer.compare(resRank(a), resRank(b)));
        List<Integer> durs = new ArrayList<>();
        for (Object d : Json.list(m, "durations")) if (d instanceof Number n) durs.add(n.intValue());
        durs.sort(Integer::compare);
        Map<String, List<String>> modes = new LinkedHashMap<>();
        if (Json.path(m, "modeAvailability") instanceof Map<?, ?> ma) {
            ma.forEach((k, val) -> modes.put(String.valueOf(k), val instanceof List<?> l ? strings(l) : List.of()));
        }
        Map<String, Object> prices = new LinkedHashMap<>();
        Object p = "request".equals(billing) ? Json.path(m, "requestPrices") : "second".equals(billing) ? Json.path(m, "secPrices") : null;
        if (p instanceof Map<?, ?> pm) pm.forEach((k, val) -> prices.put(String.valueOf(k), val));
        Long maxImg = Json.lng(m, "maxImages");
        return new VideoModel(id, group, billing, res, durs, strings(Json.list(m, "ratios")), maxImg == null ? 0 : maxImg.intValue(), modes,
                prices, priceText(billing, prices, m), Json.str(m, "desc"));
    }

    private static ImageModel image(String id, Object m) {
        Long maxImg = Json.lng(m, "maxImages");
        String price = null;
        if (Json.path(m, "imagePrices") instanceof Map<?, ?> ip && !ip.isEmpty()) {
            List<String> parts = new ArrayList<>();
            ip.forEach((k, val) -> parts.add(k + " " + val));
            boolean same = ip.values().stream().map(String::valueOf).distinct().count() == 1;
            price = same ? ip.values().iterator().next() + " 积分/ảnh" : String.join(" · ", parts) + " 积分/ảnh";
        } else if (Json.path(m, "price") instanceof Number n) {
            price = n + " 积分/ảnh";
        }
        return new ImageModel(id, strings(Json.list(m, "resolutions")), strings(Json.list(m, "ratios")), maxImg == null ? 0 : maxImg.intValue(),
                price);
    }

    private static String priceText(String billing, Map<String, Object> prices, Object m) {
        List<String> parts = new ArrayList<>();
        prices.forEach((k, val) -> parts.add(label(k) + " " + val));
        return switch (billing) {
            case "request" -> parts.isEmpty() ? "theo clip" : String.join(" · ", parts) + " 积分/clip";
            case "second" -> parts.isEmpty() ? "theo giây" : String.join(" · ", parts) + " 积分/giây";
            case "traffic" -> {
                Object t = Json.path(m, "mtokenPricing", "tiers");
                if (t instanceof Map<?, ?> tm && !tm.isEmpty()) {
                    Map.Entry<?, ?> e = tm.entrySet().iterator().next();
                    Object w = Json.path(e.getValue(), "withoutReferenceVideo");
                    yield "theo token video" + (w != null ? " (" + e.getKey() + " " + w + " 积分/M token)" : "");
                }
                yield "theo token video";
            }
            default -> billing;
        };
    }

    /** "720" → "720P"; "2K" giữ nguyên. */
    private static String label(String k) {
        return k.matches("\\d+") ? k + "P" : k;
    }

    /** Khoá theo mức phân giải trong modeAvailability / giá: "720P" → "720", "2K" → "2K". */
    public static String resKey(String res) {
        return res != null && res.matches("(?i)\\d+p") ? res.substring(0, res.length() - 1) : res;
    }

    private static int resRank(String r) {
        String k = resKey(r);
        if (k.matches("\\d+")) return Integer.parseInt(k);
        if (k.equalsIgnoreCase("2K")) return 1440;
        if (k.equalsIgnoreCase("4K")) return 2160;
        return 9999;
    }

    private static List<String> strings(List<?> l) {
        List<String> out = new ArrayList<>();
        for (Object o : l) if (o != null) out.add(String.valueOf(o));
        return out;
    }

    // ---------- tra cứu ----------

    public static List<VideoModel> videoModels() {
        load(false);
        return videos;
    }

    public static List<ImageModel> imageModels() {
        load(false);
        return images;
    }

    public static String lastError() {
        return lastError;
    }

    /** Model video theo mã; null = không có trong danh mục (đã bị Vipprompt gỡ / chưa tải được). */
    public static VideoModel video(String id) {
        if (id == null) return null;
        for (VideoModel m : videoModels()) if (m.id().equals(id)) return m;
        return null;
    }

    public static boolean isImageModel(String id) {
        return id != null && id.startsWith(IMAGE_PREFIX);
    }

    /** Model ảnh dạng chung của app (để chọn trong ô "Tạo ảnh tham chiếu"). */
    public static List<Models.ImageModel> appImageModels() {
        List<Models.ImageModel> out = new ArrayList<>();
        for (ImageModel m : imageModels()) out.add(toApp(m));
        return out;
    }

    /** Model ảnh "vp:…" của dự án; danh mục chưa tải được thì vẫn trả dạng chung (1K/2K/4K, 4 ảnh tham chiếu). */
    public static Models.ImageModel appImageModel(String id) {
        if (!isImageModel(id)) return null;
        String raw = id.substring(IMAGE_PREFIX.length());
        for (ImageModel m : images) if (m.id().equals(raw)) return toApp(m);
        return new Models.ImageModel(id, "Vipprompt · " + raw, List.of("1K", "2K", "4K"), "2K", false, 4, false);
    }

    public static ImageModel image(String id) {
        String raw = id != null && id.startsWith(IMAGE_PREFIX) ? id.substring(IMAGE_PREFIX.length()) : id;
        for (ImageModel m : imageModels()) if (m.id().equals(raw)) return m;
        return null;
    }

    private static Models.ImageModel toApp(ImageModel m) {
        List<String> sizes = m.resolutions().isEmpty() ? List.of("1K", "2K", "4K") : m.resolutions();
        String name = "Vipprompt · " + m.id() + (m.price() != null ? " – " + m.price() : "")
                + (m.maxImages() > 0 ? " · ≤" + m.maxImages() + " ảnh mẫu" : "");
        return new Models.ImageModel(IMAGE_PREFIX + m.id(), name, sizes, sizes.contains("2K") ? "2K" : sizes.get(0), false,
                Math.max(1, m.maxImages()), false);
    }
}
