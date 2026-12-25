package ark.integration.api888;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.integration.byteplus.Json;
import ark.service.Api888Service;

/** Api888Client với server 888API giả trên máy (không gọi 888api.xin thật). */
class Api888ClientTest {
    private HttpServer server;
    private Api888Client client;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/videos", ex -> {
            lastAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            String p = ex.getRequestURI().getPath();
            if ("POST".equals(ex.getRequestMethod())) {
                lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                send(ex, 200, "{\"id\":\"task_1\",\"object\":\"video\",\"status\":\"queued\"}");
            } else if (p.endsWith("/content")) {
                ex.getResponseHeaders().add("Location", "/files/v.mp4");
                send(ex, 302, "");
            } else if (p.endsWith("/task_rel")) { // 888API từ 25/12/2026: url tương đối
                send(ex, 200, "{\"id\":\"task_rel\",\"status\":\"completed\",\"progress\":100,\"url\":\"/v1/videos/task_rel/content\"}");
            } else if (p.endsWith("/task_bad")) {
                ex.getResponseHeaders().add("Retry-After", "7");
                send(ex, 429, "{\"error\":{\"message\":\"slow down\",\"code\":\"rate_limit\"}}");
            } else {
                send(ex, 200, "{\"id\":\"task_1\",\"status\":\"completed\",\"progress\":100,\"url\":\"http://127.0.0.1:"
                        + server.getAddress().getPort() + "/v1/videos/task_1/content\"}");
            }
        });
        server.createContext("/files/", ex -> {
            lastAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            send(ex, 200, "MP4DATA");
        });
        server.createContext("/v1/wallet/balance", ex -> send(ex, 402, "{\"message\":\"token quota is not enough\"}"));
        server.start();
        client = new Api888Client("http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "sk-test");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void createPollDownloadWithBearer(@TempDir Path dir) throws Exception {
        Map<String, Object> r = client.create(Map.of("model", "m", "prompt", "x", "images", List.of("https://a/1.png")));
        assertEquals("task_1", Api888Client.taskId(r));
        assertEquals("Bearer sk-test", lastAuth.get());
        assertTrue(lastBody.get().contains("\"images\":[\"https://a/1.png\"]"));
        Map<String, Object> t = client.task("task_1");
        assertEquals("completed", Json.str(t, "status"));
        Path out = dir.resolve("v/a.mp4");
        client.download("task_1", Json.str(t, "url"), out);
        assertEquals("MP4DATA", Files.readString(out));
        assertEquals("Bearer sk-test", lastAuth.get()); // redirect cùng máy chủ vẫn gửi key
    }

    @Test
    void relativeVideoLinkResolvesAgainstBaseUrl(@TempDir Path dir) throws Exception {
        Map<String, Object> t = client.task("task_rel");
        Path out = dir.resolve("v/rel.mp4");
        client.download("task_rel", Json.str(t, "url"), out);
        assertEquals("MP4DATA", Files.readString(out));
        assertEquals("Bearer sk-test", lastAuth.get());
    }

    @Test
    void resolveLinkCases() throws Exception {
        URI home = URI.create("https://888api.xin");
        assertEquals("https://888api.xin/v1/videos/t/content", Api888Client.resolveLink(home, "/v1/videos/t/content").toString());
        assertEquals("https://888api.xin/v1/videos/t/content", Api888Client.resolveLink(home, "v1/videos/t/content").toString());
        assertEquals("https://cdn.example.com/x.mp4", Api888Client.resolveLink(home, "//cdn.example.com/x.mp4").toString());
        assertEquals("https://cdn.example.com/x.mp4", Api888Client.resolveLink(home, " https://cdn.example.com/x.mp4 ").toString());
        assertFalse(Api888Client.sameOrigin(Api888Client.resolveLink(home, "//cdn.example.com/x.mp4"), home));
        assertEquals(0, assertThrows(Api888Exception.class, () -> Api888Client.resolveLink(home, "ht tp://x y")).status());
        assertEquals(0, assertThrows(Api888Exception.class, () -> Api888Client.resolveLink(home, "file:///C:/x.mp4")).status());
    }

    @Test
    void errorsAndQuota() {
        Api888Exception e = assertThrows(Api888Exception.class, () -> client.task("task_bad"));
        assertEquals(429, e.status());
        assertEquals(7, e.retryAfterSeconds());
        assertEquals("rate_limit", e.code());
        Api888Exception q = assertThrows(Api888Exception.class, () -> client.balance());
        assertTrue(q.quota());
        assertEquals("task_9", Api888Client.taskId(Map.of("task_id", "task_9")));
        assertNull(Api888Client.taskId(Map.of()));
    }

    @Test
    void keyNotSentToOtherHosts() {
        assertTrue(Api888Client.sameOrigin(URI.create("https://888api.xin/v1/x"), URI.create("https://888api.xin")));
        assertFalse(Api888Client.sameOrigin(URI.create("https://cdn.example.com/v.mp4"), URI.create("https://888api.xin")));
    }

    @Test
    void secondsFitModel() {
        assertEquals(12, Api888Service.seconds(Api888Service.model("seedance2.0-933-c5-fast"), 12));
        assertEquals(15, Api888Service.seconds(Api888Service.model("seedance2.0-933-c5-fast"), 22));
        assertEquals(4, Api888Service.seconds(Api888Service.model("seedance2.0-933-c5-fast"), 2));
        assertEquals(10, Api888Service.seconds(Api888Service.model("seedance2.0-933"), 8));
        assertEquals(15, Api888Service.seconds(Api888Service.model("seedance2.0-933-economy"), 5));
        assertEquals(25, Api888Service.seconds(Api888Service.model("seedance2.5-301010-full"), 25));
        assertEquals("image_urls", Api888Service.model("sd_2.0_mini_special").imageField());
        assertEquals("custom-x", Api888Service.model("custom-x").id());
    }

    @Test
    void modelsWithoutTypeAreReadFromEndpointsAndDescription() {
        // 21/12/2026: kk-muse có trên web 888API nhưng specs không có type → app bỏ qua
        String json = "{\"data\":["
                + "{\"model_name\":\"kk-muse-10s\",\"description\":\"kk-muse 视频模型，720P，时长固定 10 秒；最多 4 张参考图，不支持参考视频/参考音频；支持 16:9 / 9:16；支持真人写实（不卡脸）；0.8 元/条。\","
                + "\"model_price\":0.8,\"specs\":{},\"supported_endpoint_types\":[\"openai\",\"models\",\"video-create\",\"task-query\",\"content\"]},"
                + "{\"model_name\":\"chat-x\",\"specs\":{},\"supported_endpoint_types\":[\"openai\"]}"
                + "]}";
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> pricing = (java.util.Map<String, Object>) ark.integration.byteplus.Json.parse(json);
        Api888Service.Model m = ark.service.Api888ModelSpecs.mergeLive(pricing).get(0);
        assertEquals("kk-muse-10s", m.id());
        assertEquals("LIVE", m.status());
        assertEquals(10, m.min());
        assertEquals(10, m.max());
        assertEquals(4, m.maxImages());
        assertEquals(List.of("16:9", "9:16"), m.ratios());
        assertEquals("720p", m.resolution());
        assertTrue(m.note().contains("mặt người gốc"));
        assertFalse(ark.service.Api888ModelSpecs.mergeLive(pricing).stream().anyMatch(x -> x.id().equals("chat-x")));
    }

    @Test
    void livePricingMergesWithKnownModels() {
        String json = "{\"data\":["
                + "{\"model_name\":\"seedance2.5-720p-mix\",\"description\":\"720P，5–30 秒，0.24 元/秒。\",\"tags\":\"seedance2.5,video,720p\",\"model_price\":0.24,"
                + "\"specs\":{\"type\":\"video\",\"durations\":[5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30],\"resolutions\":[\"720p\"],\"ratios\":[\"16:9\",\"9:16\"],\"max_images\":30}},"
                + "{\"model_name\":\"seedance2.0-933-c5-fast\",\"description\":\"x\",\"model_price\":2.8,\"specs\":{\"type\":\"video\",\"face_support\":\"native\",\"durations\":[4,5]}},"
                + "{\"model_name\":\"gpt-image-2.5\",\"model_price\":0.05,\"specs\":{\"type\":\"image\"}},"
                + "{\"model_name\":\"MF-seedance-2.5-1080p\",\"description\":\"不支持真人素材。仅支持 30 秒\",\"model_price\":4.5,\"specs\":{\"type\":\"video\",\"durations\":[30],\"resolutions\":[\"1080P\"]}}"
                + "]}";
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> pricing = (java.util.Map<String, Object>) ark.integration.byteplus.Json.parse(json);
        java.util.List<Api888Service.Model> list = ark.service.Api888ModelSpecs.mergeLive(pricing);
        Api888Service.Model mix = list.get(0);
        assertEquals("seedance2.5-720p-mix", mix.id());
        assertEquals("2.5", mix.family());
        assertEquals("LIVE", mix.status());
        assertEquals(5, mix.min());
        assertEquals(30, mix.max());
        assertEquals(null, mix.durations());
        assertEquals(30, mix.maxImages());
        assertTrue(mix.note().startsWith("0.24 元/秒"));
        // model đã kiểm giữ giới hạn cũ (4–15s, 8000 ký tự), chỉ đổi ghi chú / trạng thái
        Api888Service.Model c5 = list.get(1);
        assertEquals(15, c5.max());
        assertEquals(8000, c5.promptMax());
        assertEquals("2.0", c5.family());
        assertTrue(c5.note().contains("mặt người gốc"));
        // ảnh không vào danh sách video; model 3D ghi rõ
        assertFalse(list.stream().anyMatch(m -> m.id().startsWith("gpt-image")));
        Api888Service.Model mf = list.get(2);
        assertEquals(30, mf.min());
        assertEquals(30, mf.max());
        assertEquals(30, Api888Service.seconds(mf, 8));
        assertEquals("1080p", mf.resolution());
        assertTrue(mf.note().contains("chỉ 3D"));
        // model cũ không còn trong bảng giá → OFF, ở cuối
        assertTrue(list.stream().anyMatch(m -> m.id().equals("sd2.5-720p-full") && "OFF".equals(m.status())));
        assertEquals("2.5", Api888Service.familyOf("sd-2.5-f2-480"));
        assertEquals("2.5", Api888Service.familyOf("官转sd2.5Flash-条"));
        assertEquals("", Api888Service.familyOf("veo-3"));
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) ex.getResponseBody().write(b);
        ex.close();
    }
}
