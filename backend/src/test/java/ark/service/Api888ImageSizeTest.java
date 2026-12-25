package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Kích thước WxH của model ảnh 888API lấy theo specs.sizes trong bảng giá. */
class Api888ImageSizeTest {
    private static final Map<String, Object> PRICING = Map.of("data", List.of(
            Map.of("model_name", "gpt-image-2", "specs", Map.of("type", "image",
                    "sizes", Map.of("16:9", Map.of("2K", "2048x1152", "4K", "3840x2160"), "1:1", Map.of("2K", "2048x2048")))),
            Map.of("model_name", "gpt-image-2.6", "specs", Map.of("type", "image",
                    "sizes", Map.of("16:9", Map.of("1K", "1672x941"))))));

    @Test
    void sizeByRatioAndLevel() {
        assertEquals("2048x1152", Api888ModelSpecs.sizeFrom(PRICING, "gpt-image-2", "16:9", "2K"));
        assertEquals("3840x2160", Api888ModelSpecs.sizeFrom(PRICING, "gpt-image-2", "16:9", "4K"));
        // mức không có → mức đầu tiên có cho tỉ lệ đó
        assertEquals("1672x941", Api888ModelSpecs.sizeFrom(PRICING, "gpt-image-2.6", "16:9", "2K"));
    }

    @Test
    void fallbackWhenPricingMissing() {
        assertEquals("2048x1152", Api888ModelSpecs.sizeFrom(Map.of(), "gpt-image-2", "16:9", "2K"));
        assertEquals("3840x2160", Api888ModelSpecs.sizeFrom(Map.of(), "gpt-image-2.6-4k", "16:9", "4K"));
        assertNull(Api888ModelSpecs.sizeFrom(Map.of(), "gemini-3-pro-image-preview", "16:9", "2K"));
        assertNull(Api888ModelSpecs.sizeFrom(Map.of(), "gpt-image-2", "9:16", "2K"));
        assertEquals("16:9", Api888ModelSpecs.sizeFrom(Map.of(), "C3-nanobanana3.1-1K", "16:9", "1K"));
    }

    /** 19/12/2026: model chỉ có specs.ratios (C3-nanobanana, MF-NanoBanana…) nhận size "16:9"; gửi trống thì ra ảnh vuông. */
    @Test
    void ratioOnlyModelsGetTheRatio() {
        Map<String, Object> p = Map.of("data", List.of(
                Map.of("model_name", "C3-nanobanana3.1-1K", "specs", Map.of("type", "image", "ratios", List.of("1:1", "16:9"), "resolutions", List.of("1K"))),
                Map.of("model_name", "MF-NanoBanana-2", "specs", Map.of("type", "image", "ratios", List.of("1:1", "16:9", "9:16")))));
        assertEquals("16:9", Api888ModelSpecs.sizeFrom(p, "C3-nanobanana3.1-1K", "16:9", "1K"));
        assertEquals("16:9", Api888ModelSpecs.sizeFrom(p, "MF-NanoBanana-2", "16:9", "4K"));
        assertEquals("16:9", Api888ModelSpecs.sizeFrom(p, "C3-nanobanana3.1-1K", "16:9", "4K"), "không gửi WxH 3840x2160 cho model chỉ nhận tỉ lệ");
    }
}
