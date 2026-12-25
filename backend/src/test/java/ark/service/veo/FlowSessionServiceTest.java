package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.dto.VeoAccountDto;
import ark.dto.VeoAccountRequest;
import ark.entity.VeoAccount;
import ark.repository.VeoAccountRepository;

/**
 * Kiểm tra tài khoản trên một "Google Flow" giả: cookie GOOD mở được phiên (tạo project, đọc credit, Google làm mới cookie);
 * cookie BAD bị chuyển sang trang đăng nhập → EXPIRED.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flow-session;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.veo-dir=${java.io.tmpdir}/studio-tool-test-flow"
})
class FlowSessionServiceTest {
    static final HttpServer FLOW;
    static final List<String> RPCS = new CopyOnWriteArrayList<>();
    static final List<String> BODIES = new CopyOnWriteArrayList<>();

    static {
        try {
            FLOW = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        FLOW.createContext("/", x -> {
            String cookie = x.getRequestHeaders().getFirst("Cookie");
            String path = x.getRequestURI().getPath();
            if (path.endsWith("/data/batchexecute")) {
                String rpc = x.getRequestURI().getQuery().replaceAll(".*rpcids=([A-Za-z0-9]+).*", "$1");
                RPCS.add(rpc);
                BODIES.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                String payload = rpc.equals("jHPbke") ? "[\\\"11111111-2222-3333-4444-555555555555\\\"]"
                        : cookie != null && cookie.contains("SID=EMPTY") ? "[null,2,3,3,null,null,[1799029354,736082000]]" : "[730]";
                String line = "[[\"wrb.fr\",\"" + rpc + "\",\"" + payload + "\",null,null,null,\"generic\"]]";
                send(x, 200, ")]}'\n\n" + line.length() + "\n" + line + "\n");
                return;
            }
            if (cookie == null || !cookie.contains("SID=GOOD") && !cookie.contains("SID=EMPTY")) {
                x.getResponseHeaders().add("Location", "https://accounts.google.com/ServiceLogin?continue=flow");
                send(x, 302, "");
                return;
            }
            x.getResponseHeaders().add("Set-Cookie", "NID=fresh; Path=/; HttpOnly");
            send(x, 200, "<script>WIZ_global_data = {\"SNlM0e\":\"AT-TOKEN\",\"FdrFJe\":\"-123\",\"cfb2h\":\"boq_labs-ai-sandbox-frontend_20261201.00_p0\"};</script>");
        });
        FLOW.start();
    }

    static void send(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) try (OutputStream o = x.getResponseBody()) {
            o.write(b);
        }
        x.close();
    }

    @DynamicPropertySource
    static void flowUrl(DynamicPropertyRegistry r) {
        r.add("app.flow-base-url", () -> "http://127.0.0.1:" + FLOW.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        FLOW.stop(0);
    }

    @Autowired VeoAccountService accounts;
    @Autowired FlowSessionService sessions;
    @Autowired VeoAccountRepository repo;
    @Autowired VeoCookieStore cookies;
    @Autowired VeoAccountKeeper keeper;
    @Autowired VeoAccountPool pool;
    @Autowired ark.repository.ScriptProjectRepository projectRepo;

    @BeforeEach
    void clean() throws Exception {
        for (VeoAccount a : repo.findAll()) {
            cookies.delete(a.getId());
            sessions.forget(a.getId());
        }
        repo.deleteAll();
        RPCS.clear();
        BODIES.clear();
    }

    private VeoAccountDto add(String name, String cookie) throws Exception {
        VeoAccountRequest r = new VeoAccountRequest();
        r.setName(name);
        r.setType("PRO");
        r.setCookie(cookie);
        return accounts.create(r);
    }

    @Test
    void goodCookieOpensSessionCreatesProjectAndReadsCredits() throws Exception {
        VeoAccountDto a = add("good", "SID=GOOD; HSID=1");
        VeoAccountDto checked = sessions.check(a.id());
        assertEquals(VeoAccount.Status.ACTIVE, checked.status());
        assertEquals(730, checked.credits());
        assertEquals("11111111-2222-3333-4444-555555555555", checked.projectId());
        assertNull(checked.lastError());
        assertEquals(List.of("jHPbke", "nzlxg"), RPCS);
        assertTrue(BODIES.get(1).contains("at=AT-TOKEN"), BODIES.get(1));
        assertEquals("SID=GOOD; HSID=1; NID=fresh", cookies.get(a.id())); // cookie Google làm mới được lưu

        // kiểm tra lần hai: đã có project → không tạo project mới
        RPCS.clear();
        sessions.check(a.id());
        assertEquals(List.of("nzlxg"), RPCS);
    }

    @Test
    void keeperRefreshesCookieAndCreditsByItself() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(keeper, "enabled", true);
        try {
            VeoAccountDto a = add("auto", "SID=GOOD");
            assertNull(accounts.list().get(0).credits());
            keeper.runTick(); // chưa kiểm tra lần nào → kiểm tra ngay
            VeoAccountDto now = accounts.list().get(0);
            assertEquals(VeoAccount.Status.ACTIVE, now.status());
            assertEquals(730, now.credits());
            assertEquals("SID=GOOD; NID=fresh", cookies.get(a.id())); // cookie mới Google trả được ghi lại
            assertTrue(now.cookieUpdatedAt() != null && now.lastCheckedAt() != null);

            RPCS.clear();
            keeper.runTick(); // vừa kiểm tra → chưa tới chu kỳ, không gọi Flow
            assertTrue(RPCS.isEmpty(), RPCS.toString());
            keeper.refreshSoon(a.id()); // bấm "làm mới ngay" / vừa dán cookie
            keeper.runTick();
            assertEquals(List.of("nzlxg"), RPCS);
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(keeper, "enabled", false);
        }
    }

    @Test
    void zeroCreditsLikeFlowMenuShows() throws Exception {
        // Google để trống ô credit khi hết credit (menu Flow: "0 tín dụng Google Flow – Đặt lại lúc …")
        VeoAccountDto a = add("empty", "SID=EMPTY");
        VeoAccountDto d = sessions.check(a.id());
        assertEquals(VeoAccount.Status.ACTIVE, d.status());
        assertEquals(0, d.credits());
        assertNull(d.lastError());
        assertEquals(java.time.Instant.ofEpochSecond(1799029354L), d.creditsResetAt());
    }

    @Test
    void benchedAccountIsUsedAgainWhenCreditsComeBack() throws Exception {
        VeoAccountDto back = add("back", "SID=GOOD; X=1");   // Flow giả: còn 730 credit
        VeoAccountDto empty = add("empty2", "SID=EMPTY");    // Flow giả: 0 credit
        pool.bench(back.id(), ark.integration.flow.FlowErrors.Kind.DAILY_QUOTA, "hết quota");
        pool.bench(empty.id(), ark.integration.flow.FlowErrors.Kind.DAILY_QUOTA, "hết quota");

        ark.entity.ScriptProject p = new ark.entity.ScriptProject();
        p.setName("chờ tài khoản");
        p.setFolder("x");
        p.setModel("m");
        p.setResolution("720p");
        p.setRatio("16:9");
        p.setEngine("VEO");
        p.setStatus(ark.entity.ScriptProject.Status.PAUSED);
        p.setPausedReason("Veo: hết tài khoản – " + ark.service.ScriptRunner.WAIT_ACCOUNT);
        p = projectRepo.save(p);
        try {
            keeper.resumeWaitingProjects(); // cả hai tài khoản đang bị loại → chưa chạy
            assertEquals(ark.entity.ScriptProject.Status.PAUSED, projectRepo.findById(p.getId()).orElseThrow().getStatus());

            keeper.recheckBenched();
            assertTrue(!pool.isBenched(back.id()), "có credit lại → dùng tiếp");
            assertTrue(pool.isBenched(empty.id()), "vẫn 0 credit → vẫn loại");

            keeper.resumeWaitingProjects();
            ark.entity.ScriptProject now = projectRepo.findById(p.getId()).orElseThrow();
            assertEquals(ark.entity.ScriptProject.Status.RUNNING, now.getStatus());
            assertNull(now.getPausedReason());
        } finally {
            pool.unbench(empty.id());
            projectRepo.deleteById(p.getId());
        }
    }

    @Test
    void expiredCookieMarksAccountExpired() throws Exception {
        VeoAccountDto a = add("old", "SID=BAD");
        VeoAccountDto checked = sessions.check(a.id());
        assertEquals(VeoAccount.Status.EXPIRED, checked.status());
        assertTrue(checked.lastError().startsWith("Cookie hết hạn"), checked.lastError());
        assertTrue(RPCS.isEmpty());
    }
}
