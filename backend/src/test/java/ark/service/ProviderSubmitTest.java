package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import com.sun.net.httpserver.HttpServer;

import ark.config.Config;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;

/** Mọi nguồn clip / ảnh: máy chủ lỗi hoặc đứt mạng ngay lúc gửi thì có thể đã tính tiền → đúng một lượt gửi rồi hỏi người dùng. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:provider-submit;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class ProviderSubmitTest {
    private static final Set<String> PAID = Set.of("POST /v1/videos/generations", "POST /v1/videos", "POST /api/web/create", "POST /images/generations");
    private static final List<String> CALLS = new CopyOnWriteArrayList<>();
    /** 0 = đứt kết nối sau khi nhận. */
    private static volatile int status;
    private static volatile String body = "<html>Bad gateway</html>";
    private static final HttpServer HTTP = start();

    private static HttpServer start() {
        try {
            HttpServer h = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            h.setExecutor(Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "fake-provider");
                t.setDaemon(true);
                return t;
            }));
            h.createContext("/", x -> {
                try (x) {
                    x.getRequestBody().readAllBytes();
                    String call = x.getRequestMethod() + " " + x.getRequestURI().getPath();
                    CALLS.add(call);
                    boolean paid = PAID.contains(call);
                    if (paid && status == 0) return;
                    int code = paid ? status : call.endsWith("/i.jpeg") ? 500 : 200;
                    byte[] b = (paid ? body : "{\"jobs\":[],\"clientToken\":\"t\",\"ok\":true}").getBytes(StandardCharsets.UTF_8);
                    x.sendResponseHeaders(code, b.length);
                    x.getResponseBody().write(b);
                }
            });
            h.start();
            return h;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired ApplicationContext ctx;
    @Autowired ark.service.access.WorkGate gate;
    @Autowired Config config;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptReferenceRepository references;
    @Autowired ark.service.api888.Api888Accounts accounts;

    @BeforeEach
    void setUp() {
        gate.close();
        String u = url();
        config.setBaseUrl(u);
        config.setApiKey("gia");
        config.setString("upscale_enabled", "false");
        config.setOutputDir(Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("boyesir_base_url", u);
        config.setBoyesirKey("sk-gia");
        config.setString("botsd_base_url", u);
        config.setBotsdUsername("a");
        config.setBotsdPassword("b");
        config.setBotsdToken("t");
        config.setString("api888_base_url", u);
        if (accounts.all().isEmpty()) accounts.add("gia", "sk-gia-1234567890");
        CALLS.clear();
        body = "<html>Bad gateway</html>";
    }

    @AfterEach
    void clean() throws Exception {
        gate.close();
        Thread.sleep(1500);
        projects.deleteAll();
        clips.deleteAll();
        references.deleteAll();
    }

    @AfterAll
    static void stop() {
        HTTP.stop(0);
    }

    private static String url() {
        return "http://127.0.0.1:" + HTTP.getAddress().getPort();
    }

    private static long paid() {
        return CALLS.stream().filter(PAID::contains).count();
    }

    private static void waitFor(BooleanSupplier ok, int seconds) throws InterruptedException {
        for (int i = 0; i < seconds * 5 && !ok.getAsBoolean(); i++) Thread.sleep(200);
    }

    private ScriptClip clip(String provider) throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 1);
        p.setProvider(provider);
        projects.save(p);
        ScriptClip c = clips.findByProjectIdOrderBySeq(p.getId()).get(0);
        c.setRefCodes(null);
        return clips.save(c);
    }

    @ParameterizedTest
    @CsvSource({"API888,503", "API888,524", "API888,502", "API888,0", "BOTSD,500", "BOTSD,503", "BOTSD,0", "BOYESIR,502", "BOYESIR,0"})
    void unclearSubmitIsSentOnce(String provider, int code) throws Exception {
        status = code;
        ScriptClip c = clip(provider);
        gate.open();
        waitFor(() -> clips.findById(c.getId()).orElseThrow().maybeSent() || paid() > 1, 40);
        Thread.sleep(4000);
        assertEquals(1, paid(), CALLS.toString());
        ScriptClip now = clips.findById(c.getId()).orElseThrow();
        assertTrue(now.maybeSent(), now.getStatus() + " " + now.getError());
        assertEquals(ScriptProject.Status.PAUSED, projects.findById(c.getProjectId()).orElseThrow().getStatus());
    }

    /** 888API nói rõ chưa tạo việc thì vẫn tự gửi lại. */
    @Test
    void refusedSubmitIsSentAgain() throws Exception {
        status = 503;
        body = "{\"error\":{\"code\":\"RELAY_BUSY\",\"message\":\"busy\"}}";
        ScriptClip c = clip("API888");
        gate.open();
        waitFor(() -> paid() > 1, 40);
        assertTrue(paid() > 1, CALLS.toString());
        assertNull(clips.findById(c.getId()).orElseThrow().getSendingAt());
    }

    /** Ảnh BytePlus: lỗi máy chủ, đứt mạng, hoặc đã tạo xong mà tải hỏng đều đã tính tiền. */
    @ParameterizedTest
    @ValueSource(ints = {500, 0, 200})
    void unclearImageIsMadeOnce(int code) throws Exception {
        status = code;
        if (code == 200) body = "{\"data\":[{\"url\":\"" + url() + "/i.jpeg\",\"size\":\"1x1\"}]}";
        ScriptProject p = ScriptFixtures.runningProject(ctx, 0);
        p.setStatus(ScriptProject.Status.PAUSED);
        projects.save(p);
        ScriptReference r = new ScriptReference();
        r.setProjectId(p.getId());
        r.setCode("LOC-2");
        r.setKind(ScriptReference.Kind.LOCATION);
        r.setImagePrompt("a quiet street");
        r.setImageStatus(ScriptReference.ImageStatus.PENDING);
        Long id = references.save(r).getId();
        gate.open();
        waitFor(() -> references.findById(id).orElseThrow().getImageStatus() == ScriptReference.ImageStatus.FAILED || paid() > 1, 40);
        Thread.sleep(3000);
        assertEquals(1, paid(), CALLS.toString());
        assertEquals(ScriptReference.ImageStatus.FAILED, references.findById(id).orElseThrow().getImageStatus());
    }
}
