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
 * Đọc bảng giá / thông số model của 888API: model ảnh, cỡ ảnh, thời lượng video, ghi chú model.
 * Tách từ Api888Service.java ngày 25/12/2026 (giữ nguyên logic).
 */
public final class Api888ModelSpecs {
    private final Api888Service sr;

    Api888ModelSpecs(Api888Service sr) {
        this.sr = sr;
    }

    static ark.integration.byteplus.Models.ImageModel img(String id, String name, List<String> sizes, String def, int maxRefs) {
        return new ark.integration.byteplus.Models.ImageModel(Api888Service.IMAGE_PREFIX + id, name, sizes, def, false, maxRefs, false);
    }
    /** Bảng giá → model ảnh (specs.type = image). Bỏ model trả ảnh ghép 4 ô (Midjourney) – không dùng làm ảnh tham chiếu được. */
    static List<ark.integration.byteplus.Models.ImageModel> mergeLiveImages(Map<String, Object> pricing) {
        Map<String, ark.integration.byteplus.Models.ImageModel> known = new LinkedHashMap<>();
        for (var m : Api888Service.IMAGE_MODELS) known.put(m.id(), m);
        List<ark.integration.byteplus.Models.ImageModel> on = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Object o : Json.list(pricing, "data")) {
            String id = Json.str(o, "model_name");
            Object specs = Json.path(o, "specs");
            if (id == null || id.isBlank() || !"image".equals(typeOf(o)) || Json.path(specs, "output_layout") != null
                    || !seen.add(Api888Service.IMAGE_PREFIX + id)) continue;
            var k = known.get(Api888Service.IMAGE_PREFIX + id);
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
        for (var k : Api888Service.IMAGE_MODELS) {
            if (!seen.contains(k.id())) {
                out.add(new ark.integration.byteplus.Models.ImageModel(k.id(), k.name() + " · OFF (không còn trong bảng giá)", k.sizes(),
                        k.defaultSize(), k.sequential(), k.maxRefs(), k.outputFormat()));
            }
        }
        return out;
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
    /** Bảng giá /api/pricing → danh sách model video (đang bán trước, model cũ đã gỡ sau). */
    public static List<Api888Service.Model> mergeLive(Map<String, Object> pricing) {
        Map<String, Api888Service.Model> known = new LinkedHashMap<>();
        for (Api888Service.Model m : Api888Service.MODELS) known.put(m.id(), m);
        List<Api888Service.Model> on = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Object o : Json.list(pricing, "data")) {
            String id = Json.str(o, "model_name");
            Object specs = Json.path(o, "specs");
            if (id == null || id.isBlank() || !"video".equals(typeOf(o)) || !seen.add(id)) continue;
            String desc = Json.str(o, "description");
            String search = ((Json.str(o, "tags") == null ? "" : Json.str(o, "tags")) + " " + (desc == null ? "" : desc)).trim();
            String note = liveNote(o, desc);
            Api888Service.Model k = known.get(id);
            on.add(k != null ? k.withLive("LIVE", note, search) : fromSpecs(id, specs, note, search, desc));
        }
        if (on.isEmpty()) return List.of();
        List<Api888Service.Model> out = new ArrayList<>(on);
        for (Api888Service.Model k : Api888Service.MODELS) if (!seen.contains(k.id())) out.add(k.withLive("OFF", "không còn trong bảng giá 888API (gỡ / bảo trì) · " + k.note(), ""));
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
    static Api888Service.Model fromSpecs(String id, Object specs, String note, String search) {
        return fromSpecs(id, specs, note, search, null);
    }
    /**
     * Model mới (chưa có trong MODELS): giới hạn lấy từ specs; specs thiếu thì đọc mô tả của bảng giá
     * ("时长固定 10 秒", "4~15 秒", "最多 4 张参考图", "支持 16:9 / 9:16", "720P").
     */
    static Api888Service.Model fromSpecs(String id, Object specs, String note, String search, String desc) {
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
        return new Api888Service.Model(id, id, min, max, range ? null : List.copyOf(secs), resolution, ratios.isEmpty() ? Api888Service.SIX : List.copyOf(ratios),
                mi instanceof Number n ? n.intValue() : descImages != null ? descImages : 9, mp instanceof Number n ? n.intValue() : 0, "images", note,
                Api888Service.familyOf(id), "LIVE", search);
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
}
