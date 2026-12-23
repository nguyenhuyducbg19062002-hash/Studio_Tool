package ark.service.oneroute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 1Route: thời lượng gửi theo model, kích thước ảnh GPT Image, body tạo video đúng tài liệu. */
class OneRouteServiceTest {
    @Test
    void secondsRoundUpOrClamp() {
        var mini = OneRouteService.videoModel("seedance-2.0-mini-720p");
        assertEquals(10, OneRouteService.seconds(mini, 8));
        assertEquals(15, OneRouteService.seconds(mini, 20));
        var s25 = OneRouteService.videoModel("seedance-2.5-slow-stable-native-720p");
        assertEquals(12, OneRouteService.seconds(s25, 12));
        assertEquals(30, OneRouteService.seconds(s25, 45));
        var m903 = OneRouteService.videoModel("seedance-2.0-slow-mini-903-720p");
        assertEquals(10, OneRouteService.seconds(m903, 6));
    }

    @Test
    void openAiSizesRespectLimits() {
        assertEquals("2560x1440", OneRouteService.openAiSize("16:9", "2K"));
        assertEquals("3840x2160", OneRouteService.openAiSize("16:9", "4K"));
        assertEquals("1536x864", OneRouteService.openAiSize("16:9", "1K"));
        String sq = OneRouteService.openAiSize("1:1", "4K");
        String[] wh = sq.split("x");
        long px = Long.parseLong(wh[0]) * Long.parseLong(wh[1]);
        assertTrue(px <= 8_294_400L && Integer.parseInt(wh[0]) % 16 == 0, sq);
        assertEquals("auto", OneRouteService.openAiSize("adaptive", "2K"));
    }

    @Test
    void videoBodyMatchesDocs() {
        var m = OneRouteService.videoModel("seedance-2.0-slow-fast-flex-720p");
        Map<String, Object> b = OneRouteService.videoBody(m, "a cat", 7, "21:9", true, List.of("https://x/a.png"));
        assertEquals("seedance-2.0-slow-fast-flex-720p", b.get("model"));
        assertEquals(10, b.get("seconds"));
        assertEquals("720p", b.get("resolution"));
        assertEquals("16:9", b.get("aspect_ratio"), "tỉ lệ model không nhận → 16:9");
        assertEquals(List.of(Map.of("url", "https://x/a.png", "role", "reference_image")), b.get("images"));
        assertFalse(OneRouteService.videoBody(m, "a", 5, "16:9", false, List.of()).containsKey("images"));
    }

    @Test
    void imageModelsUseOwnPrefix() {
        assertTrue(OneRouteService.isImageModel("1r:openai/gpt-image-2"));
        assertEquals("2K", OneRouteService.imageModel("1r:google/gemini-nano-banana-3").defaultSize());
        assertFalse(OneRouteService.isImageModel("888:gpt-image-2"));
    }
}
