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
        assertEquals("2048x1152", Api888Service.sizeFrom(PRICING, "gpt-image-2", "16:9", "2K"));
        assertEquals("3840x2160", Api888Service.sizeFrom(PRICING, "gpt-image-2", "16:9", "4K"));
        // mức không có → mức đầu tiên có cho tỉ lệ đó
        assertEquals("1672x941", Api888Service.sizeFrom(PRICING, "gpt-image-2.6", "16:9", "2K"));
    }

    @Test
    void fallbackWhenPricingMissing() {
        assertEquals("2048x1152", Api888Service.sizeFrom(Map.of(), "gpt-image-2", "16:9", "2K"));
        assertEquals("3840x2160", Api888Service.sizeFrom(Map.of(), "gpt-image-2.6-4k", "16:9", "4K"));
        assertNull(Api888Service.sizeFrom(Map.of(), "gemini-3-pro-image-preview", "16:9", "2K"));
        assertNull(Api888Service.sizeFrom(Map.of(), "gpt-image-2", "9:16", "2K"));
    }
}
