package ark.service.vipprompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import ark.integration.byteplus.Json;
import ark.integration.vipprompt.VippromptClient;

/** Vipprompt: đọc danh mục /api/relay/groups, body tạo video đúng tài liệu, vòng gửi – hỏi tiến độ – tải video với máy chủ giả. */
class VippromptServiceTest {
    private static final String CATALOG = """
            {"ok":true,"groups":[
             {"name":"视频","type":"video","models":[
              {"id":"Lz-sd-2.5-官KEY","billingMode":"traffic","resolutions":["1080P","480P","720P"],"durations":[30,4,5,15],
               "ratios":["16:9","9:16","1:1"],"maxImages":30,"modeAvailability":{"480":["reference"],"720":["reference","first_frame"],"1080":["first_frame"]},
               "mtokenPricing":{"tiers":{"720P":{"withoutReferenceVideo":56}}}},
              {"id":"Lz-SD2.6-条","billingMode":"request","resolutions":["720P"],"durations":[4,30],"ratios":["16:9"],"maxImages":10,
               "requestPrices":{"720":3.9}}]},
             {"name":"Lz-GPT","type":"chat","models":[{"id":"gpt-x"}]},
             {"name":"图片","type":"image","models":[
              {"id":"Lz-gpt-image-2-超分","resolutions":["1K","2K","4K"],"ratios":["1:1","16:9"],"maxImages":4,"imagePrices":{"1K":0.02,"2K":0.02}}]}]}
            """;

    @SuppressWarnings("unchecked")
    private static void loadCatalog() {
        VippromptCatalog.parse((Map<String, Object>) Json.parse(CATALOG));
    }

    @Test
    void catalogKeepsVideoAndImageOnly() {
        loadCatalog();
        var m = VippromptCatalog.video("Lz-sd-2.5-官KEY");
        assertNotNull(m);
        assertEquals(List.of("480P", "720P", "1080P"), m.resolutions(), "sắp theo độ phân giải");
        assertEquals(List.of(4, 5, 15, 30), m.durations());
        assertTrue(m.price().contains("token"));
        assertEquals("720P 3.9 积分/clip", VippromptCatalog.video("Lz-SD2.6-条").price());
        assertEquals(null, VippromptCatalog.video("gpt-x"));
        var img = VippromptCatalog.appImageModel("vp:Lz-gpt-image-2-超分");
        assertEquals(4, img.maxRefs());
        assertEquals("2K", img.defaultSize());
        assertTrue(VippromptCatalog.isImageModel("vp:abc"));
        assertFalse(VippromptCatalog.isImageModel("1r:openai/gpt-image-2"));
    }

    @Test
    void videoBodyMatchesDocs() {
        loadCatalog();
        var m = VippromptCatalog.video("Lz-sd-2.5-官KEY");
        assertEquals(15, VippromptService.seconds(m, 8));
        assertEquals(30, VippromptService.seconds(m, 45));
        assertEquals("720P", VippromptService.resolution(m, null));
        assertEquals("1080P", VippromptService.resolution(m, "1080p"));
        assertTrue(VippromptService.allowsReference(m, "720P"));
        assertFalse(VippromptService.allowsReference(m, "1080P"));
        Map<String, Object> b = VippromptService.videoBody(m, "a cat", 5, "21:9", "720P", List.of("https://vipprompt.cn/g/a.png"));
        assertEquals("Lz-sd-2.5-官KEY", b.get("model"));
        assertEquals(5, b.get("duration"));
        assertEquals("16:9", b.get("ratio"), "tỉ lệ model không nhận → 16:9");
        assertEquals(List.of(Map.of("type", "reference_image", "url", "https://vipprompt.cn/g/a.png")), b.get("media"));
        assertFalse(VippromptService.videoBody(m, "a", 5, "16:9", "720P", List.of()).containsKey("media"));
    }

    @Test
    void submitPollDownloadWithFakeServer(@TempDir Path dir) throws Exception {
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger polls = new AtomicInteger();
        String[] seenTaskHeader = new String[1];
        srv.createContext("/v1/reference-media", ex -> {
            assertEquals("application/octet-stream", ex.getRequestHeaders().getFirst("Content-Type"));
            assertEquals(64, ex.getRequestHeaders().getFirst("X-Content-SHA256").length());
            reply(ex, 200, "{\"ok\":true,\"url\":\"/g/ref-1.png\"}");
        });
        srv.createContext("/v1/videos", ex -> {
            if (ex.getRequestMethod().equals("POST")) {
                seenTaskHeader[0] = ex.getRequestHeaders().getFirst("X-LF-Task-ID");
                reply(ex, 202, "{\"ok\":true,\"status\":\"accepted\",\"id\":\"" + seenTaskHeader[0] + "\"}");
                return;
            }
            String body = polls.incrementAndGet() < 2 ? "{\"status\":\"running\",\"phase\":\"generating\"}"
                    : "{\"status\":\"succeeded\",\"video_url\":\"/v/done.mp4\"}";
            reply(ex, 200, body);
        });
        srv.createContext("/v/done.mp4", ex -> reply(ex, 200, "MP4DATA"));
        srv.start();
        try {
            String base = "http://127.0.0.1:" + srv.getAddress().getPort();
            VippromptClient c = new VippromptClient(base, "k");
            Path img = Files.writeString(dir.resolve("a.png"), "png");
            assertEquals(base + "/g/ref-1.png", c.uploadReference(img, "image"));
            String id = VippromptService.newTaskId("clip1");
            Map<String, Object> r = c.createVideo(Map.of("model", "m", "prompt", "p"), id);
            assertEquals(id, seenTaskHeader[0]);
            assertEquals(id, Json.str(r, "id"));
            VippromptService svc = new VippromptService(null);
            var done = svc.await(c, id, s -> {}, () -> false);
            assertEquals(base + "/v/done.mp4", done.url());
            Path out = dir.resolve("out.mp4");
            c.download(done.url(), out);
            assertEquals("MP4DATA", Files.readString(out));
        } finally {
            srv.stop(0);
        }
    }

    private static void reply(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws java.io.IOException {
        ex.getRequestBody().readAllBytes();
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream o = ex.getResponseBody()) {
            o.write(b);
        }
    }
}
