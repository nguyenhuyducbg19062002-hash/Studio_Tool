package ark.integration.boyesir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.integration.byteplus.Json;
import ark.service.BoyesirService;

/** BoyesirClient / BoyesirService với server boyesir giả trên máy (không gọi boyesir.com thật). */
class BoyesirClientTest {
    private HttpServer server;
    private BoyesirClient client;
    private String base;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final List<String> auths = new ArrayList<>();
    private final AtomicInteger polls = new AtomicInteger();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/v1/videos/generations", ex -> {
            auths.add(ex.getRequestHeaders().getFirst("Authorization"));
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (lastBody.get().contains("\"model\":\"broke\"")) {
                send(ex, 402, "{\"detail\":\"余额不足\"}");
                return;
            }
            send(ex, 200, "{\"task_id\":\"canvas_vid_1\",\"status\":\"queued\"}");
        });
        server.createContext("/v1/tasks/", ex -> {
            auths.add(ex.getRequestHeaders().getFirst("Authorization"));
            String id = ex.getRequestURI().getPath().substring("/v1/tasks/".length());
            if (id.equals("bad")) {
                send(ex, 200, "{\"status\":\"failed\",\"error\":\"参考图包含真实人物，平台不支持\"}");
            } else if (polls.incrementAndGet() < 2) {
                send(ex, 200, "{\"status\":\"processing\"}");
            } else {
                send(ex, 200, "{\"status\":\"succeeded\",\"result\":{\"videos\":[\"" + base + "/assets/output/x.mp4\"]}}");
            }
        });
        server.createContext("/api/ai/upload", ex -> {
            auths.add(ex.getRequestHeaders().getFirst("Authorization"));
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
            boolean ok = ct.startsWith("multipart/form-data; boundary=") && body.contains("name=\"files\"; filename=\"cat.png\"")
                    && body.contains("Content-Type: image/png") && body.contains("PNGDATA");
            send(ex, ok ? 200 : 400, ok ? "{\"files\":[{\"url\":\"https://gf.boyesir.com/a/ai_ref_1.png\",\"name\":\"cat.png\",\"kind\":\"image\"}]}"
                    : "{\"detail\":\"bad upload\"}");
        });
        server.createContext("/assets/", ex -> {
            auths.add(String.valueOf(ex.getRequestHeaders().getFirst("Authorization")));
            send(ex, 200, "MP4DATA");
        });
        server.createContext("/api/model-pricing", ex -> {
            auths.add(String.valueOf(ex.getRequestHeaders().getFirst("Authorization")));
            send(ex, 200, PRICING);
        });
        server.start();
        client = new BoyesirClient(base + "/v1/", "sk-test");
    }

    static final String PRICING = """
            {"currency":"CNY","count":3,"models":[
             {"model":"nd-seedance-2.0-720p","kind":"sec","rates":{"720p":0.7,"720p_v":1.2},"unit":"CNY/sec","default_duration":5,"max_duration":15},
             {"model":"kling-3.0-turbo","kind":"sec","rates":{"720p":0.85,"1080p":1,"2k":1.15,"4k":1.4},"unit":"CNY/sec","default_duration":5,"max_duration":12},
             {"model":"seedance2.0-480p","kind":"item","price":4.5,"unit":"CNY/item"},
             {"model":"lec-mf-minimax-h3","kind":"item_by_res","prices":{"720p":3.2,"1080p":3.7},"unit":"CNY/item","max_duration":15}]}
            """;

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void createPollDownloadWithBearer(@TempDir Path dir) throws Exception {
        Map<String, Object> r = client.create(Map.of("model", "nd-seedance-2.0-720p", "prompt", "x", "images", List.of("https://a/1.png")));
        assertEquals("canvas_vid_1", BoyesirClient.taskId(r));
        assertEquals("Bearer sk-test", auths.get(0));
        assertTrue(lastBody.get().contains("\"images\":[\"https://a/1.png\"]"));
        assertEquals("processing", Json.str(client.task("canvas_vid_1"), "status"));
        Map<String, Object> t = client.task("canvas_vid_1");
        String url = BoyesirClient.videoUrl(t);
        assertEquals(base + "/assets/output/x.mp4", url);
        Path out = dir.resolve("v/a.mp4");
        client.download(url, out);
        assertEquals("MP4DATA", Files.readString(out));
        assertFalse(Files.exists(dir.resolve("v/a.mp4.part")));
    }

    @Test
    void uploadSendsMultipartFilesField(@TempDir Path dir) throws Exception {
        Path img = dir.resolve("cat.png");
        Files.writeString(img, "PNGDATA");
        assertEquals("https://gf.boyesir.com/a/ai_ref_1.png", client.upload(img));
    }

    @Test
    void errorsReadDetailField() {
        BoyesirException e = assertThrows(BoyesirException.class, () -> client.create(Map.of("model", "broke", "prompt", "x")));
        assertEquals(402, e.status());
        assertTrue(e.quota());
        assertEquals("余额不足", e.getMessage());
        assertEquals("API key 无效", BoyesirClient.error(401, "{\"detail\":\"API key 无效\"}").getMessage());
        assertEquals("Invalid URL", BoyesirClient.error(404, "{\"error\":{\"message\":\"Invalid URL\",\"type\":\"x\"}}").getMessage());
        assertEquals("API key boyesir sai hoặc đã bị xoá", BoyesirClient.error(401, "<html>").getMessage());
    }

    @Test
    void pricingBecomesModelListWithoutKey() throws Exception {
        List<BoyesirService.Model> models = BoyesirService.parseModels(new BoyesirClient(base, null).pricing());
        assertEquals("null", auths.get(auths.size() - 1)); // bảng giá không gửi key
        assertEquals(4, models.size());
        BoyesirService.Model nd = models.stream().filter(m -> m.id().equals("nd-seedance-2.0-720p")).findFirst().orElseThrow();
        assertEquals("Seedance", nd.family());
        assertEquals(List.of("720p"), nd.resolutions()); // bỏ mức _v (giá khi có video tham chiếu)
        assertEquals(4, nd.min());
        assertEquals(15, nd.max());
        assertEquals("720p ¥0.7/giây", nd.price());
        BoyesirService.Model kling = models.stream().filter(m -> m.family().equals("Kling")).findFirst().orElseThrow();
        assertEquals(List.of("720p", "1080p", "2k", "4k"), kling.resolutions());
        assertEquals(12, kling.max());
        BoyesirService.Model item = models.stream().filter(m -> m.id().equals("seedance2.0-480p")).findFirst().orElseThrow();
        assertEquals(List.of("480p"), item.resolutions()); // lấy từ tên model
        assertEquals("¥4.5/video", item.price());
        BoyesirService.Model hailuo = models.stream().filter(m -> m.id().equals("lec-mf-minimax-h3")).findFirst().orElseThrow();
        assertEquals("MiniMax / Hailuo", hailuo.family());
        assertEquals(List.of("720p", "1080p"), hailuo.resolutions());
        assertEquals("1080p", BoyesirService.resolution(hailuo, "1080P"));
        assertEquals("720p", BoyesirService.resolution(hailuo, "4k"));
        assertNull(BoyesirService.resolution(new BoyesirService.Model("x", "Khác", "custom", List.of(), 4, 15, 5, ""), "720p"));
        assertEquals(15, BoyesirService.seconds(nd, 40));
        assertEquals(4, BoyesirService.seconds(nd, 2));
    }

    @Test
    void awaitPollsUntilVideoOrReportsFailure() throws Exception {
        BoyesirService svc = new BoyesirService(null, null, null);
        List<String> said = new ArrayList<>();
        long t0 = System.currentTimeMillis();
        BoyesirService.Outcome o = svc.await(client, "canvas_vid_1", said::add, () -> false);
        assertEquals(base + "/assets/output/x.mp4", o.url());
        assertTrue(System.currentTimeMillis() - t0 < 15_000);
        assertTrue(said.get(0).contains("đang tạo"), said.toString());
        BoyesirService.BoyesirTaskFailed f = assertThrows(BoyesirService.BoyesirTaskFailed.class,
                () -> svc.await(client, "bad", s -> { }, () -> false));
        assertTrue(f.getMessage().contains("真实人物"));
        assertTrue(ark.integration.flow.FlowErrors.friendly(f.getMessage()).title().contains("người thật"));
        assertTrue(svc.await(client, "canvas_vid_1", s -> { }, () -> true).cancelled());
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) ex.getResponseBody().write(b);
        ex.close();
    }
}
