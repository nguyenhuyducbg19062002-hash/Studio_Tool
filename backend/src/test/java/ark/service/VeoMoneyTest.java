package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.dto.VeoAccountRequest;
import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.entity.VeoAccount;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import ark.repository.VeoAccountRepository;
import ark.service.veo.FlowCaptchaService;
import ark.service.veo.FlowSessionService;
import ark.service.veo.FlowVideoService;
import ark.service.veo.VeoAccountPool;
import ark.service.veo.VeoAccountService;
import ark.service.veo.VeoCookieStore;
import ark.service.veo.VeoModels;

/** Google Flow giả: đã có mã video thì mọi trục trặc mạng / tải / quá giờ chỉ hỏi tiếp; đứt lúc gửi thì không tự gửi lại. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:veo-money;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.flow-video-max-wait-ms=6000",
        "app.veo-dir=${java.io.tmpdir}/veo-money-run"
})
class VeoMoneyTest {
    static final HttpServer FLOW;
    /** Phản hồi của RPC tạo video: OK, UNSAFE (nội dung bị chặn), BUSY (envelope e,4). Tài khoản cookie QUOTA luôn hết lượt ngày. */
    static final AtomicReference<String> MODE = new AtomicReference<>("OK");
    static final java.util.concurrent.atomic.AtomicBoolean ALL = new java.util.concurrent.atomic.AtomicBoolean();
    static final java.util.concurrent.atomic.AtomicBoolean DROP = new java.util.concurrent.atomic.AtomicBoolean();
    /** Cắt kết nối ngay lúc gửi lệnh tạo (Flow đã nhận yêu cầu). */
    static final java.util.concurrent.atomic.AtomicBoolean DROP_SUBMIT = new java.util.concurrent.atomic.AtomicBoolean();
    static final List<String> CALLS = new CopyOnWriteArrayList<>();

    static {
        try {
            FLOW = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        FLOW.createContext("/", x -> {
            if (ALL.get()) { x.close(); return; }
            String cookie = String.valueOf(x.getRequestHeaders().getFirst("Cookie"));
            if (!x.getRequestURI().getPath().endsWith("/data/batchexecute")) {
                send(x, "<script>{\"SNlM0e\":\"AT\",\"FdrFJe\":\"1\",\"cfb2h\":\"boq_labs-ai-sandbox-frontend_20261201.00_p0\"}</script>");
                return;
            }
            String rpc = x.getRequestURI().getQuery().replaceAll(".*rpcids=([A-Za-z0-9]+).*", "$1");
            String body = URLDecoder.decode(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), StandardCharsets.UTF_8);
            String who = cookie.contains("QUOTA") ? "quota" : cookie.contains("SID=A") ? "A" : "B";
            if (rpc.equals("as29s") && DROP.get()) { CALLS.add("DROP"); x.close(); return; }
            CALLS.add(who + ":" + rpc + (body.contains("[\\\"tok-") ? "+captcha" : ""));
            if (DROP_SUBMIT.get() && (rpc.equals("YhhmEf") || rpc.equals("MZZa6b"))) { x.close(); return; }
            if (rpc.equals("as29s") && !MODE.get().equals("OK")) { send(x, frame("[[\"wrb.fr\",\"as29s\",\"[]\",null,null,null,\"generic\"]]")); return; }
            if (rpc.equals("jwpduf") && MODE.get().equals("JOB_FAILED")) {
                send(x, frame("[[\"wrb.fr\",\"jwpduf\",\"[null,null,[[\\\"vid-1\\\",null,null,null,null,[null,null,null,null,null,null,null,null,[4,[null,\\\"PUBLIC_ERROR_AUDIO_FILTERED\\\"]]]]]]\",null,null,null,\"generic\"]]"));
                return;
            }
            String payload = switch (rpc) {
                case "jHPbke" -> "[\\\"11111111-2222-3333-4444-55555555555" + who.length() + "\\\"]";
                case "maseQ" -> "[[\\\"img-media-1\\\"]]";
                case "YhhmEf", "MZZa6b" -> null;
                case "as29s" -> "[[\\\"https://flow-content.google/video/vid-1?sig\\\\u003dx\\\"]]";
                case "ogiZ0b" -> "[null,[[\\\"https://flow-content.google/image/0123abcd-1111-2222-3333-444455556666\\\"]]]";
                default -> "[]";
            };
            if (payload == null) {
                if (who.equals("quota")) {
                    send(x, frame("[[\"wrb.fr\",\"" + rpc + "\",null,null,null,[3,null,[[\"x\",[\"PUBLIC_ERROR_DAILY_QUOTA_REACHED\"]]]],\"generic\"]]"));
                    return;
                }
                switch (MODE.get()) {
                    case "UNSAFE" -> send(x, frame("[[\"wrb.fr\",\"" + rpc + "\",null,null,null,[3,null,[[\"x\",[\"PUBLIC_ERROR_UNSAFE_GENERATION\"]]]],\"generic\"]]"));
                    case "BUSY" -> send(x, frame("[[\"e\",4,null,null,180]]"));
                    default -> send(x, frame("[[\"wrb.fr\",\"" + rpc + "\",\"[null,null,null,[[\\\"vid-1\\\"]]]\",null,null,null,\"generic\"]]"));
                }
                return;
            }
            send(x, frame("[[\"wrb.fr\",\"" + rpc + "\",\"" + payload + "\",null,null,null,\"generic\"]]"));
        });
        FLOW.start();
    }

    static String frame(String line) {
        return ")]}'\n\n" + line.length() + "\n" + line + "\n";
    }

    static void send(HttpExchange x, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(200, b.length);
        try (OutputStream o = x.getResponseBody()) {
            o.write(b);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.flow-base-url", () -> "http://127.0.0.1:" + FLOW.getAddress().getPort());
    }

    @AfterAll
    static void stopFlow() {
        FLOW.stop(0);
    }

    @MockBean FlowCaptchaService captcha;
    @MockBean ark.service.veo.FlowRpcGate gate; // không chờ giãn cách / nghỉ thật trong test
    @SpyBean FlowVideoService videos;

    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptReferenceRepository references;
    @Autowired FileLibraryService fileLibrary;
    @Autowired VeoAccountRepository accountRepo;
    @Autowired VeoAccountService accounts;
    @Autowired VeoCookieStore cookies;
    @Autowired FlowSessionService sessions;
    @Autowired VeoAccountPool pool;
    @Autowired ScriptService scripts;
    @Autowired ark.service.veo.FlowGenerationService flowPages;
    @Autowired JobService jobService;

    @Autowired ark.service.access.WorkGate workGate;

    @BeforeEach
    void clean() throws Exception {
        workGate.open(); // như đã đăng nhập
        clips.deleteAll();
        references.deleteAll();
        projects.deleteAll();
        for (VeoAccount a : accountRepo.findAll()) {
            cookies.delete(a.getId());
            sessions.forget(a.getId());
            pool.release(a.getId(), true);
        }
        accountRepo.deleteAll();
        CALLS.clear();
        MODE.set("OK");
        ALL.set(false);
        DROP.set(false);
        DROP_SUBMIT.set(false);
        downloadFails = false;
        when(captcha.token(anyString())).thenAnswer(i -> "tok-" + i.getArgument(0));
        // link flow-content giả không tải được → ghi file video giả
        doAnswer(i -> {
            if (downloadFails) throw new IOException("đứt lúc tải");
            Path t = i.getArgument(1);
            Files.createDirectories(t.getParent());
            Files.write(t, new byte[4096]);
            return null;
        }).when(videos).download(anyString(), any(Path.class), any());
    }

    private Long account(String name, String type, String cookie) throws Exception {
        VeoAccountRequest r = new VeoAccountRequest();
        r.setName(name);
        r.setType(type);
        r.setCookie(cookie);
        return accounts.create(r).id();
    }

    private ScriptClip runOne(boolean fallback, String refFile, Predicate<ScriptClip> until) throws Exception {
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
        if (refFile != null) {
            Path img = fileLibrary.root().resolve("assets").resolve(p.getFolder()).resolve("CHAR-1.jpg");
            Files.createDirectories(img.getParent());
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", img.toFile());
            GeneratedFile f = fileLibrary.recordFor(p.getId(), new ark.integration.byteplus.SavedOutput(img, null), "test", "", null);
            ScriptReference r = new ScriptReference();
            r.setProjectId(p.getId());
            r.setCode("CHAR-1");
            r.setKind(ScriptReference.Kind.CHARACTER);
            r.setFileId(f.getId());
            references.save(r);
            c.setRefCodes("CHAR-1");
        }
        c = clips.save(c);
        for (int i = 0; i < 80; i++) {
            ScriptClip now = clips.findById(c.getId()).orElseThrow();
            if (until.test(now)) return now;
            Thread.sleep(500);
        }
        return clips.findById(c.getId()).orElseThrow();
    }

    private volatile boolean downloadFails;

    private static long sends() {
        return CALLS.stream().filter(x -> x.contains("YhhmEf") || x.contains("MZZa6b")).count();
    }

    private ScriptClip after(Long id, Predicate<ScriptClip> until) throws Exception {
        for (int i = 0; i < 120 && !until.test(clips.findById(id).orElseThrow()); i++) Thread.sleep(500);
        return clips.findById(id).orElseThrow();
    }

    private static boolean ended(ScriptClip c) {
        return c.getStatus() == ScriptClip.Status.FAILED || c.getStatus() == ScriptClip.Status.SUCCEEDED;
    }

    /** Hết số lần thử mà việc chưa hỏng thật: còn mã; bấm "Chạy lại clip lỗi" thì lấy đúng video đó, không gửi lần hai. */
    private void keepsVideoThenRetryFetchesIt(Long account, Runnable repair) throws Exception {
        ScriptClip c = runOne(true, null, VeoMoneyTest::ended);
        for (int i = 0; i < 3 && !ended(c); i++) c = after(c.getId(), VeoMoneyTest::ended);
        assertEquals(1, sends(), CALLS.toString());
        assertEquals(ScriptClip.Status.FAILED, c.getStatus(), c.getError());
        assertEquals("veo:" + account + ":vid-1", c.getTaskId());
        assertNull(c.getEngine(), "việc còn sống thì không chuyển Seedance");
        repair.run();
        scripts.retryFailed(c.getProjectId());
        c = after(c.getId(), VeoMoneyTest::ended);
        assertEquals(ScriptClip.Status.SUCCEEDED, c.getStatus(), c.getError());
        assertEquals(1, sends());
    }

    @Test
    void networkLostWhileFollowingKeepsTheVideo() throws Exception {
        Long a = account("acc-A", "PRO", "SID=A");
        DROP.set(true);
        keepsVideoThenRetryFetchesIt(a, () -> DROP.set(false));
    }

    @Test
    void waitingTooLongKeepsTheVideo() throws Exception {
        Long a = account("acc-A", "PRO", "SID=A");
        MODE.set("SLOW");
        keepsVideoThenRetryFetchesIt(a, () -> MODE.set("OK"));
    }

    @Test
    void downloadErrorKeepsTheVideo() throws Exception {
        Long a = account("acc-A", "PRO", "SID=A");
        downloadFails = true;
        keepsVideoThenRetryFetchesIt(a, () -> downloadFails = false);
    }

    @Test
    void networkLostWhileSendingAsksThePerson() throws Exception {
        account("acc-A", "PRO", "SID=A");
        account("acc-B", "PRO", "SID=B");
        DROP_SUBMIT.set(true);
        ScriptClip c = runOne(true, null, VeoMoneyTest::ended);
        Thread.sleep(4000);
        assertEquals(1, sends(), CALLS.toString());
        assertEquals(ScriptClip.Status.FAILED, c.getStatus());
        assertTrue(c.getError().contains("Chưa chắc"), c.getError());
        assertNull(c.getEngine());
        assertEquals(ScriptProject.Status.PAUSED, projects.findById(c.getProjectId()).orElseThrow().getStatus());
    }

    @Test
    void videoThatReallyFailedGivesUpItsTask() throws Exception {
        account("acc-A", "PRO", "SID=A");
        MODE.set("JOB_FAILED");
        ScriptClip c = runOne(false, null, VeoMoneyTest::ended);
        assertEquals(ScriptClip.Status.FAILED, c.getStatus());
        assertTrue(c.getError().contains("PUBLIC_ERROR_AUDIO_FILTERED"), c.getError());
        assertNull(c.getTaskId());
        assertEquals(1, sends());
    }
}
