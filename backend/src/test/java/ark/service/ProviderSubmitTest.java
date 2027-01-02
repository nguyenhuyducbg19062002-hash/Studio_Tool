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
    private static final Set<String> PAID = Set.of("POST /v1/videos/generations", "POST /v1/videos", "POST /api/web/create", "POST /images/generations",
            "POST /contents/generations/tasks");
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
        if (!p.getProvider().equals("BYTEPLUS")) c.setRefCodes(null);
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

    private static final List<String> SOURCES = List.of("BYTEPLUS", "API888", "BOTSD", "BOYESIR");

    private List<ScriptClip> runAll(String answer) throws Exception {
        String[] a = answer.split("\\|", 2);
        status = Integer.parseInt(a[0]);
        body = a[1];
        List<ScriptClip> all = new java.util.ArrayList<>();
        for (String s : SOURCES) all.add(clip(s));
        gate.open();
        waitFor(() -> all.stream().allMatch(c -> {
            ScriptClip n = clips.findById(c.getId()).orElseThrow();
            return n.getStatus() == ScriptClip.Status.FAILED || n.getError() != null;
        }), 30);
        Thread.sleep(6000);
        return all.stream().map(c -> clips.findById(c.getId()).orElseThrow()).toList();
    }

    private static String show(List<ScriptClip> all) {
        StringBuilder b = new StringBuilder(CALLS.toString());
        for (int i = 0; i < all.size(); i++) {
            ScriptClip c = all.get(i);
            b.append("\n").append(SOURCES.get(i)).append(' ').append(c.getStatus()).append(" maybe=").append(c.maybeSent()).append(' ').append(c.getError());
        }
        return b.toString();
    }

    /** Nhận (2xx) mà không đọc được, hết giờ ở máy chủ, cổng trung gian báo lỗi: có thể đã nhận việc. */
    @ParameterizedTest
    @ValueSource(strings = {"200|<html>ok</html>", "200|{}", "408|<html>Request Timeout</html>", "302|",
            "503|upstream connect error, reset reason: Connection refused"})
    void unreadableAnswerIsNeverSentAgain(String answer) throws Exception {
        List<ScriptClip> all = runAll(answer);
        assertEquals(SOURCES.size(), paid(), show(all));
        assertTrue(all.stream().allMatch(ScriptClip::maybeSent), show(all));
    }

    /** Lời từ chối rõ ràng: báo lỗi, không coi là mất mạng, không gửi lại, không bắt xác nhận trả tiền lần hai. */
    @ParameterizedTest
    @ValueSource(strings = {"403|{\"error\":{\"code\":\"AccessDenied\",\"message\":\"Permission denied for this model\"}}",
            "400|{\"error\":{\"code\":\"InvalidParameter\",\"message\":\"image url: connection refused\"}}",
            "200|{\"error\":{\"code\":\"bad\",\"message\":\"model is closed\"}}"})
    void clearRefusalIsReportedOnce(String answer) throws Exception {
        List<ScriptClip> all = runAll(answer);
        assertEquals(SOURCES.size(), paid(), show(all));
        for (ScriptClip c : all) {
            assertTrue(!c.maybeSent() && c.getSendingAt() == null && c.getTaskId() == null, show(all));
            assertTrue(c.getError() != null && !c.getError().startsWith(ClipErrorPolicy.NO_NETWORK), show(all));
        }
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

    private ScriptReference makeImage(String answer) throws Exception {
        String[] a = answer.split("\\|", 2);
        status = Integer.parseInt(a[0]);
        body = a[1];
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
        waitFor(() -> references.findById(id).orElseThrow().getImageStatus() == ScriptReference.ImageStatus.FAILED || paid() > 1, 30);
        Thread.sleep(3000);
        return references.findById(id).orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"200|<html>ok</html>", "200|{}", "200|{\"data\":[{}]}", "408|<html>Request Timeout</html>"})
    void imageAnswerWithoutImageIsNotMadeAgain(String answer) throws Exception {
        ScriptReference r = makeImage(answer);
        assertEquals(1, paid(), CALLS.toString());
        assertTrue(r.maybeSent(), r.getImageStatus() + " " + r.getImageError());
    }

    @ParameterizedTest
    @ValueSource(strings = {"200|{\"error\":{\"message\":\"prompt is not allowed\"}}", "200|{\"data\":[{\"error\":{\"code\":\"x\",\"message\":\"prompt is not allowed\"}}]}"})
    void refusedImageIsReportedOnce(String answer) throws Exception {
        ScriptReference r = makeImage(answer);
        assertEquals(1, paid(), CALLS.toString());
        assertEquals(ScriptReference.ImageStatus.FAILED, r.getImageStatus());
        assertTrue(!r.maybeSent() && r.getImageError().contains("prompt is not allowed"), r.getImageError());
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
