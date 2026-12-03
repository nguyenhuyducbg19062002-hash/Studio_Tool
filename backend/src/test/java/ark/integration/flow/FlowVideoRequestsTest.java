package ark.integration.flow;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ark.integration.byteplus.Json;

/** Payload / phân tích phản hồi Flow so với dữ liệu thật Vidora đã ghi lại (flowModelFixtures, flowVideoStatusFixtures). */
class FlowVideoRequestsTest {
    static Map<?, ?> fixture(String name) throws Exception {
        try (InputStream in = FlowVideoRequestsTest.class.getResourceAsStream("/flow/" + name)) {
            return (Map<?, ?>) Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void omniTextVideoPayloadMatchesCapturedRequest() throws Exception {
        Map<?, ?> f = fixture("flowModelFixtures.json");
        for (String[] c : new String[][] {{"macaron_cookie_t2v_10s", "cat"}, {"macaron_cookie_t2v_15s", "dog"}}) {
            int seconds = Integer.parseInt(c[0].replaceAll(".*_(\\d+)s$", "$1"));
            String key = FlowVideoRequests.modelKey("omi-1.2", false, seconds);
            assertEquals(c[0], key);
            Object built = FlowVideoRequests.video(c[1], key, 1, List.of(), "request", "workflow", "project", "captcha", "batch");
            assertEquals(Json.write(f.get(c[0])), Json.write(built));
        }
    }

    @Test
    void bananaImagePayloadsMatchCapturedRequests() throws Exception {
        Map<?, ?> f = fixture("flowModelFixtures.json");
        // BELUGA2/3/4 = Banana 2.1 với mức suy nghĩ thấp / vừa / cao (prompt cat / dog / snake), ảnh dọc (2), seed 123
        String[][] cases = {{"BELUGA2", "banana-2.1", "low", "cat"}, {"BELUGA3", "banana-2.1", "medium", "dog"},
                {"BELUGA4", "banana-2.1", "high", "snake"}, {"GEM_PIX_2", "banana-pro", null, "cat"}, {"HARBOR_SEAL", "banana-2-lite", null, "dog"}};
        for (String[] c : cases) {
            Object built = FlowImageRequests.image(c[3], FlowImageRequests.model(c[1]), c[2], 2, List.of(), 123, "request", "workflow",
                    "project", "captcha", "batch");
            assertEquals(Json.write(f.get(c[0])), Json.write(built), c[0]);
        }
        assertEquals(1, FlowImageRequests.aspect("1:1"));
        assertEquals(3, FlowImageRequests.aspect("16:9"));
        assertEquals("https://flow-content.google/image/ab-12?x=1",
                FlowImageRequests.imageUrl(Json.parse("[[\"https://flow-content.google/image/ab-12?x\u003d1\"]]")));
    }

    @Test
    void urlsAreReadFromParsedJsonWithoutTrailingCommas() {
        // Link có chữ ký đứng trước phần tử khác: đọc từ toString() sẽ dính dấu phẩy vào cuối → Google trả 403
        Object res = Json.parse("[null,[[\"0123abcd-1111-2222-3333-444455556666\",\"https://flow-content.google/image/0123abcd?Expires=1&Signature=a_b\",3]]]");
        assertEquals("https://flow-content.google/image/0123abcd?Expires=1&Signature=a_b", FlowImageRequests.imageUrl(res));
        Object vid = Json.parse("[[\"[\\\"https://flow-content.google/video/v1?x=1\\\",2]\"]]");
        assertEquals("https://flow-content.google/video/v1?x=1", FlowVideoRequests.videoUrl(vid));
    }

    @Test
    void modelKeys() {
        assertEquals("veo_3_1_r2v_lite", FlowVideoRequests.modelKey("veo_3_lite", true, 8));
        assertEquals("veo_3_1_t2v_lite", FlowVideoRequests.modelKey("veo_3_lite", false, 8));
        assertEquals("veo_3_1_r2v_lite_low_priority", FlowVideoRequests.modelKey("veo_3_1_t2v_lite_low_priority", true, 8));
        assertEquals("veo_3_1_t2v_lite_low_priority", FlowVideoRequests.modelKey("veo_3_1_t2v_lite_low_priority", false, 8));
        assertEquals("veo_3_1_t2v_lite_4s_low_priority", FlowVideoRequests.modelKey("veo_3_1_t2v_lite_low_priority", false, 4));
        assertEquals("macaron_cookie_r2v_6s", FlowVideoRequests.modelKey("omi-1.2", true, 6));
        assertEquals(1, FlowVideoRequests.aspect("9:16"));
        assertEquals(2, FlowVideoRequests.aspect("16:9"));
    }

    @Test
    void imageVideoPayloadShape() {
        String json = Json.write(FlowVideoRequests.video("p", "veo_3_1_r2v_lite", 2, List.of("a", "b"), "r", "w", "proj", "tok", "batch"));
        assertEquals("[[[[null,null,[[[\"p\"]]]],[[null,\"a\"],[null,\"b\"]],\"veo_3_1_r2v_lite\",2,null,[null,null,null,null,\"r\",\"w\"]]],"
                + "[null,22,null,null,null,\"proj\",null,null,null,null,[\"tok\",1]],[\"batch\",2]]", json);
    }

    @Test
    void videoStatusFailuresMatchVidora() throws Exception {
        Map<?, ?> cases = (Map<?, ?>) fixture("flowVideoStatusFixtures.json").get("cases");
        for (String k : List.of("67", "93")) {
            Object st = cases.get(k);
            String id = (String) Json.path(st, 2, 0, 0);
            FlowException e = assertThrows(FlowException.class, () -> FlowVideoRequests.checkVideoFailure(st, id));
            assertEquals("PUBLIC_ERROR_IP_INPUT_IMAGE", e.code());
            assertEquals(FlowErrors.Kind.INPUT_IMAGE, e.kind());
            assertTrue(e.getMessage().contains("IP_PROHIBITED"), e.getMessage());
        }
        for (String k : List.of("57", "84", "149")) {
            Object st = cases.get(k);
            assertDoesNotThrow(() -> FlowVideoRequests.checkVideoFailure(st, (String) Json.path(st, 2, 0, 0)));
        }
    }

    @Test
    void responseParsing() {
        Object created = Json.parse("[null,null,[[\"11111111-aaaa-bbbb-cccc-222222222222\",null]],[[\"vid-1\"]]]");
        assertEquals("vid-1", FlowVideoRequests.videoId(created, List.of()));
        Object scan = Json.parse("[\"proj-00000000-0000-0000-0000-000000000000\",\"x 99999999-aaaa-bbbb-cccc-dddddddddddd\"]");
        assertEquals("99999999-aaaa-bbbb-cccc-dddddddddddd",
                FlowVideoRequests.videoId(scan, List.of("00000000-0000-0000-0000-000000000000")));
        assertEquals("https://flow-content.google/video/abc?x=1&y=2",
                FlowVideoRequests.videoUrl(Json.parse("[null,[\"https://flow-content.google/video/abc?x\\u003d1\\u0026y\\u003d2\"]]")));
        assertEquals("abc-id", FlowVideoRequests.uploadedId(Json.parse("[[\"abc-id\"]]")));
    }

    @Test
    void imagesAreShrunkToJpegOnWhite() throws Exception {
        BufferedImage big = new BufferedImage(3000, 1500, BufferedImage.TYPE_INT_ARGB);
        byte[] jpg = FlowImages.jpeg(big);
        BufferedImage back = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpg));
        assertEquals(1280, back.getWidth());
        assertEquals(640, back.getHeight());
        assertEquals(0xFFFFFF, back.getRGB(10, 10) & 0xFFFFFF, "nền trong suốt → trắng");
        assertTrue(javax.imageio.ImageIO.getImageReadersByFormatName("webp").hasNext(), "đọc được WebP");
    }
}
