package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.config.Config;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.service.veo.VeoEngineService;
import ark.service.veo.VeoModels;

/**
 * Kịch bản chạy Veo qua một engine giả (HTTP giống Vidora): Veo làm được → lưu video; Veo lỗi → clip chuyển sang Seedance
 * (nếu dự án bật dự phòng) hoặc báo lỗi. BytePlus trỏ vào cổng đóng nên không có gì được gửi ra ngoài.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:veo-fallback;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class VeoFallbackTest {
    static final HttpServer ENGINE;
    /** Kết quả job mà engine giả trả về: JSON của "result". */
    static final AtomicReference<String> RESULT = new AtomicReference<>();
    static final AtomicReference<String> LAST_SUBMIT = new AtomicReference<>();

    static {
        try {
            ENGINE = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        ENGINE.createContext("/api/health", x -> send(x, 200, "{\"ok\":true}"));
        ENGINE.createContext("/api/accounts", x -> send(x, 200,
                "{\"acc-pro\":{\"type\":\"pro\",\"cookie\":\"secret\"},\"acc-ultra\":{\"type\":\"ultra\"},\"acc-free\":{\"type\":\"free\"}}"));
        ENGINE.createContext("/api/generation-jobs", x -> {
            if ("POST".equals(x.getRequestMethod())) {
                LAST_SUBMIT.set(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                send(x, 202, "{\"success\":true,\"jobId\":\"job-1\",\"status\":\"queued\"}");
            } else {
                send(x, 200, "{\"success\":true,\"status\":\"done\",\"result\":" + RESULT.get() + "}");
            }
        });
        ENGINE.createContext("/video-proxy", x -> {
            byte[] mp4 = new byte[4096];
            x.sendResponseHeaders(200, mp4.length);
            try (OutputStream o = x.getResponseBody()) {
                o.write(mp4);
            }
        });
        ENGINE.start();
    }

    static void send(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length);
        try (OutputStream o = x.getResponseBody()) {
            o.write(b);
        }
    }

    @AfterAll
    static void stopEngine() {
        ENGINE.stop(0);
    }

    @TestConfiguration
    static class FakeConfig {
        @Bean
        @Primary
        Config testConfig() throws IOException {
            Config c = mock(Config.class);
            when(c.apiKey()).thenReturn("test-key");
            when(c.baseUrl()).thenReturn("http://127.0.0.1:9"); // cổng đóng – không gọi được BytePlus
            when(c.outputDir()).thenReturn(java.nio.file.Files.createTempDirectory("veo-test-out"));
            when(c.accessKey()).thenReturn("");
            when(c.secretKey()).thenReturn("");
            when(c.assetGroup()).thenReturn("");
            when(c.projectName()).thenReturn("");
            when(c.veoPort()).thenReturn(ENGINE.getAddress().getPort());
            when(c.veoEngineDir()).thenReturn("");
            when(c.nodePath()).thenReturn("");
            when(c.veoAutoStart()).thenReturn(false);
            return c;
        }
    }

    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired VeoEngineService veo;

    @BeforeEach
    void clean() {
        clips.deleteAll();
        projects.deleteAll();
    }

    private ScriptClip runOne(boolean fallback, Predicate<ScriptClip> until) throws InterruptedException {
        ScriptProject p = new ScriptProject();
        p.setName("Veo test");
        p.setFolder("veo-test-" + System.nanoTime());
        p.setModel("dreamina-seedance-2-0-260128");
        p.setResolution("720p");
        p.setRatio("9:16");
        p.setEngine("VEO");
        p.setVeoFallback(fallback);
        p.setMaxAttempts(2);
        p.setStatus(ScriptProject.Status.RUNNING);
        p = projects.save(p);
        ScriptClip c = new ScriptClip();
        c.setProjectId(p.getId());
        c.setCode("001");
        c.setSeq(1);
        c.setDuration(8);
        c.setPrompt("A cat walks on the beach");
        c = clips.save(c);
        for (int i = 0; i < 60; i++) {
            ScriptClip now = clips.findById(c.getId()).orElseThrow();
            if (until.test(now)) return now;
            Thread.sleep(500);
        }
        return clips.findById(c.getId()).orElseThrow();
    }

    @Test
    void veoSuccessSavesVideo() throws Exception {
        RESULT.set("{\"success\":true,\"account\":\"acc-pro\",\"media\":[{\"downloadUrl\":\"https://flow-content.google/v.mp4\"}]}");
        ScriptClip c = runOne(true, x -> x.getStatus() == ScriptClip.Status.SUCCEEDED || x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.SUCCEEDED, c.getStatus(), c.getError());
        assertNotNull(c.getFileId());
        assertEquals("veo:job-1", c.getTaskId());
        assertNull(c.getEngine());
        String body = LAST_SUBMIT.get();
        assertTrue(body.contains("\"videoModel\":\"veo_3_lite\""), body);
        assertTrue(body.contains("\"mode\":\"text-to-video\""), body);
        assertTrue(body.contains("\"aspectRatio\":\"9:16\""), body);
        // chỉ tài khoản Pro / Ultra, không lộ cookie
        assertTrue(body.contains("acc-pro") && body.contains("acc-ultra") && !body.contains("acc-free"), body);
    }

    @Test
    void contentErrorFallsBackToSeedance() throws Exception {
        RESULT.set("{\"success\":false,\"error\":\"Prompt bị chặn\",\"errorCode\":\"PUBLIC_ERROR_UNSAFE_GENERATION\",\"retryable\":false}");
        ScriptClip c = runOne(true, x -> "SEEDANCE".equals(x.getEngine()));
        assertEquals("SEEDANCE", c.getEngine());
        assertTrue(c.getFallbackReason().contains("PUBLIC_ERROR_UNSAFE_GENERATION"), c.getFallbackReason());
    }

    @Test
    void contentErrorWithoutFallbackFails() throws Exception {
        RESULT.set("{\"success\":false,\"error\":\"Prompt bị chặn\",\"errorCode\":\"PUBLIC_ERROR_UNSAFE_GENERATION\",\"retryable\":false}");
        ScriptClip c = runOne(false, x -> x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.FAILED, c.getStatus());
        assertNull(c.getEngine());
        assertTrue(c.getError().startsWith("Veo [PUBLIC_ERROR_UNSAFE_GENERATION]"), c.getError());
    }

    @Test
    void retryableErrorTriesVeoAgainThenFallsBack() throws Exception {
        RESULT.set("{\"success\":false,\"error\":\"FLOW_BUSY_RETRY_LATER\",\"retryable\":true}");
        ScriptClip c = runOne(true, x -> "SEEDANCE".equals(x.getEngine()));
        assertEquals("SEEDANCE", c.getEngine());
        assertTrue(c.getFallbackReason().startsWith("hết 2 lần thử Veo"), c.getFallbackReason());
    }

    @Test
    void ultraOnlyModelPicksUltraAccounts() {
        assertEquals(List.of("acc-ultra"), veo.accountsFor(null, VeoModels.model("veo_3_1_t2v_lite_low_priority")));
        assertEquals(List.of("acc-pro"), veo.accountsFor("acc-pro, gone", VeoModels.model("veo_3_lite")));
    }

    @Test
    void durationsFollowEngineRules() {
        assertEquals(8, VeoModels.seconds("veo_3_lite", 5, false));
        assertEquals(10, VeoModels.seconds("omi-1.2", 9, false));
        assertEquals(15, VeoModels.seconds("omi-1.2", 30, false));
        assertEquals(4, VeoModels.seconds("veo_3_1_t2v_lite_low_priority", 3, true));
        assertEquals(8, VeoModels.seconds("veo_3_1_t2v_lite_low_priority", 3, false));
    }
}
