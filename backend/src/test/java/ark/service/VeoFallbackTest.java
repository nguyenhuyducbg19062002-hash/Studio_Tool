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

/**
 * Kịch bản hàng loạt chạy Veo bằng code Java trên một "Google Flow" giả: tạo video, lỗi nội dung → Seedance,
 * tài khoản hết lượt ngày → clip sang tài khoản khác, Google bận → thử lại rồi Seedance. Captcha là mock (không mở Chrome),
 * BytePlus trỏ vào cổng đóng nên không có gì gửi ra ngoài.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:veo-fallback;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.veo-dir=${java.io.tmpdir}/studio-tool-test-veo-run"
})
class VeoFallbackTest {
    static final HttpServer FLOW;
    /** Phản hồi của RPC tạo video: OK, UNSAFE (nội dung bị chặn), BUSY (envelope e,4). Tài khoản cookie QUOTA luôn hết lượt ngày. */
    static final AtomicReference<String> MODE = new AtomicReference<>("OK");
    static final List<String> CALLS = new CopyOnWriteArrayList<>();

    static {
        try {
            FLOW = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        FLOW.createContext("/", x -> {
            String cookie = String.valueOf(x.getRequestHeaders().getFirst("Cookie"));
            if (!x.getRequestURI().getPath().endsWith("/data/batchexecute")) {
                send(x, "<script>{\"SNlM0e\":\"AT\",\"FdrFJe\":\"1\",\"cfb2h\":\"boq_labs-ai-sandbox-frontend_20261201.00_p0\"}</script>");
                return;
            }
            String rpc = x.getRequestURI().getQuery().replaceAll(".*rpcids=([A-Za-z0-9]+).*", "$1");
            String body = URLDecoder.decode(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), StandardCharsets.UTF_8);
            String who = cookie.contains("QUOTA") ? "quota" : cookie.contains("SID=A") ? "A" : "B";
            CALLS.add(who + ":" + rpc + (body.contains("[\\\"tok-") ? "+captcha" : ""));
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
        when(captcha.token(anyString())).thenAnswer(i -> "tok-" + i.getArgument(0));
        // link flow-content giả không tải được → ghi file video giả
        doAnswer(i -> {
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

    @Test
    void textVideoSucceeds() throws Exception {
        Long a = account("acc-A", "PRO", "SID=A");
        ScriptClip c = runOne(true, null, x -> x.getStatus() == ScriptClip.Status.SUCCEEDED || x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.SUCCEEDED, c.getStatus(), c.getError());
        assertNotNull(c.getFileId());
        assertEquals("veo:" + a + ":vid-1", c.getTaskId());
        assertNull(c.getEngine());
        assertTrue(CALLS.contains("A:YhhmEf+captcha"), CALLS.toString());
    }

    @Test
    void imageVideoUploadsReferenceOnce() throws Exception {
        account("acc-A", "PRO", "SID=A");
        ScriptClip c = runOne(true, "CHAR-1", x -> x.getStatus() == ScriptClip.Status.SUCCEEDED || x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.SUCCEEDED, c.getStatus(), c.getError());
        assertTrue(CALLS.contains("A:maseQ+captcha") && CALLS.contains("A:MZZa6b+captcha"), CALLS.toString());
    }

    @Test
    void contentErrorFallsBackToSeedance() throws Exception {
        account("acc-A", "PRO", "SID=A");
        MODE.set("UNSAFE");
        ScriptClip c = runOne(true, null, x -> "SEEDANCE".equals(x.getEngine()));
        assertEquals("SEEDANCE", c.getEngine());
        assertTrue(c.getFallbackReason().contains("PUBLIC_ERROR_UNSAFE_GENERATION"), c.getFallbackReason());
    }

    @Test
    void contentErrorWithoutFallbackFails() throws Exception {
        account("acc-A", "PRO", "SID=A");
        MODE.set("UNSAFE");
        ScriptClip c = runOne(false, null, x -> x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.FAILED, c.getStatus());
        assertTrue(c.getError().startsWith("Veo [PUBLIC_ERROR_UNSAFE_GENERATION]"), c.getError());
    }

    @Test
    void dailyQuotaAccountIsBenchedAndClipMovesToNextAccount() throws Exception {
        Long q = account("a-quota", "PRO", "SID=QUOTA");
        Long b = account("b-ok", "PRO", "SID=B");
        ScriptClip c = runOne(true, null, x -> x.getStatus() == ScriptClip.Status.SUCCEEDED || x.getStatus() == ScriptClip.Status.FAILED);
        assertEquals(ScriptClip.Status.SUCCEEDED, c.getStatus(), c.getError());
        assertEquals("veo:" + b + ":vid-1", c.getTaskId());
        assertTrue(pool.isBenched(q));
    }

    @Test
    void busyRetriesVeoThenFallsBack() throws Exception {
        account("acc-A", "PRO", "SID=A");
        MODE.set("BUSY");
        ScriptClip c = runOne(true, null, x -> "SEEDANCE".equals(x.getEngine()));
        assertEquals("SEEDANCE", c.getEngine());
        assertTrue(c.getFallbackReason().startsWith("hết 2 lần thử Veo"), c.getFallbackReason());
    }

    @Test
    void noUsableAccountFallsBack() throws Exception {
        ScriptClip c = runOne(true, null, x -> "SEEDANCE".equals(x.getEngine()));
        assertTrue(c.getFallbackReason().startsWith("Chưa có tài khoản Google Flow"), c.getFallbackReason());
    }

    @Test
    void veoProjectMakesReferenceImagesWithFlow() throws Exception {
        account("acc-A", "PRO", "SID=A");
        ScriptProject p = new ScriptProject();
        p.setName("Veo ảnh");
        p.setFolder("veo-img-" + System.nanoTime());
        p.setModel("dreamina-seedance-2-0-260128");
        p.setResolution("720p");
        p.setRatio("9:16");
        p.setEngine("VEO");
        p = projects.save(p);
        ScriptReference r = new ScriptReference();
        r.setProjectId(p.getId());
        r.setCode("CHAR-9");
        r.setKind(ScriptReference.Kind.CHARACTER);
        r.setImagePrompt("portrait of a young woman, studio light");
        r = references.save(r);
        // ảnh mặt người dùng chọn → được tải lên Flow làm tham chiếu khi tạo ảnh chính
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png);
        assertEquals("CHAR-9", scripts.setFace(p.getId(), "CHAR-9", "mat.png", new java.io.ByteArrayInputStream(png.toByteArray())));
        r = references.findById(r.getId()).orElseThrow();
        assertNotNull(r.getFaceFileId());
        r.setImageStatus(ScriptReference.ImageStatus.PENDING);
        r = references.save(r);
        for (int i = 0; i < 60; i++) {
            ScriptReference now = references.findById(r.getId()).orElseThrow();
            if (now.getImageStatus() == ScriptReference.ImageStatus.REVIEW || now.getImageStatus() == ScriptReference.ImageStatus.FAILED) break;
            Thread.sleep(500);
        }
        ScriptReference done = references.findById(r.getId()).orElseThrow();
        assertEquals(ScriptReference.ImageStatus.REVIEW, done.getImageStatus(), done.getImageError());
        assertNotNull(done.getPendingFileId());
        assertTrue(CALLS.contains("A:ogiZ0b+captcha"), CALLS.toString());
        assertTrue(CALLS.contains("A:maseQ+captcha"), "ảnh mặt phải được tải lên Flow: " + CALLS);
        assertTrue(ScriptImageRunner.withNote("a woman", ScriptImageRunner.FACE_NOTE, false).endsWith(ScriptImageRunner.FACE_NOTE));
        assertEquals("OUTFIT VARIANT of X", ScriptImageRunner.withNote("OUTFIT VARIANT of X", ScriptImageRunner.OUTFIT_NOTE, true));
        assertEquals("flow-banana-2.1", fileLibrary.get(done.getPendingFileId()).getModel());
    }

    @Test
    void oneAccountRuns20VideosAnd40ImagesAtOnce() throws Exception {
        Long a = account("acc-A", "PRO", "SID=A");
        List<VeoAccount> list = pool.candidates(null, VeoModels.model("veo_3_lite"));
        for (int i = 0; i < 20; i++) assertEquals(a, pool.acquire(list).getId(), "video " + (i + 1));
        assertNull(pool.acquire(list), "video thứ 21 phải chờ");
        for (int i = 0; i < 40; i++) assertNotNull(pool.acquire(list, VeoAccountPool.Kind.IMAGE), "ảnh " + (i + 1));
        assertNull(pool.acquire(list, VeoAccountPool.Kind.IMAGE), "ảnh thứ 41 phải chờ");
        assertEquals(20, pool.capacity(list, VeoAccountPool.Kind.VIDEO));
        for (int i = 0; i < 20; i++) pool.release(a);
        for (int i = 0; i < 40; i++) pool.release(a, VeoAccountPool.Kind.IMAGE);
    }

    @Test
    void wholeAppRunsAtMost50OfEachKindAcrossAccounts() throws Exception {
        for (int i = 0; i < 6; i++) account("acc-" + i, "PRO", "SID=" + i);
        List<VeoAccount> list = pool.candidates(null, VeoModels.model("veo_3_lite"));
        assertEquals(50, pool.capacity(list, VeoAccountPool.Kind.VIDEO), "6 tài khoản × 20 video nhưng cả app tối đa 50");
        List<Long> got = new java.util.ArrayList<>();
        for (int i = 0; i < 50; i++) got.add(pool.acquire(list).getId());
        assertNull(pool.acquire(list), "video thứ 51 phải chờ");
        assertTrue(got.stream().distinct().count() >= 5, "chia đều cho các tài khoản");
        got.forEach(pool::release);
    }

    @Test
    void imageAndVideoPagesCanUseGoogleFlow() throws Exception {
        account("acc-A", "PRO", "SID=A");
        ark.dto.JobDto img = flowPages.image(java.util.Map.of("prompt", "a red apple", "model", "banana-pro", "ratio", "1:1", "count", 2));
        ark.dto.JobDto vid = flowPages.video(java.util.Map.of("prompt", "a cat walks", "model", "omi-1.2", "ratio", "9:16", "duration", 9));
        for (ark.dto.JobDto j : List.of(img, vid)) {
            ark.dto.JobDto now = jobService.get(j.id());
            for (int i = 0; i < 60 && now.status() == ark.entity.JobRecord.Status.RUNNING; i++) {
                Thread.sleep(500);
                now = jobService.get(j.id());
            }
            assertEquals(ark.entity.JobRecord.Status.SUCCEEDED, now.status(), now.error() + " " + now.logs());
            assertEquals(j == img ? 2 : 1, now.files().size());
        }
        assertTrue(CALLS.contains("A:ogiZ0b+captcha") && CALLS.contains("A:YhhmEf+captcha"), CALLS.toString());
    }

    @Test
    void ultraOnlyModelPicksUltraAccounts() throws Exception {
        account("p", "PRO", "SID=A");
        account("u", "ULTRA", "SID=B");
        assertEquals(List.of("u"), pool.candidates(null, VeoModels.model("veo_3_1_t2v_lite_low_priority")).stream().map(VeoAccount::getName).toList());
        assertEquals(List.of("p"), pool.candidates("p, gone", VeoModels.model("veo_3_lite")).stream().map(VeoAccount::getName).toList());
    }
}
