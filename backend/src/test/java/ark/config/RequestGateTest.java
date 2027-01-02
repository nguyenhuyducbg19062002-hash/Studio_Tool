package ark.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.service.LicenseService;
import ark.service.ScriptService;

/** 02/01/2027: bốn bộ lọc chạy trên Tomcat thật, gửi dòng yêu cầu thô (thư viện HTTP hay tự sửa đường dẫn trước khi gửi). */
class RequestGateTest {
    static final LicenseService license = mock(LicenseService.class);
    static final ScriptService scripts = mock(ScriptService.class);
    static ServletWebServerApplicationContext ctx;
    static int port;

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
    @Import({LicenseGateFilter.class, LocalOriginFilter.class, ListCacheResetFilter.class, NoCacheIndexFilter.class, Probe.class})
    static class App {
        @Bean LicenseService license() { return license; }
        @Bean ScriptService scripts() { return scripts; }
    }

    @RestController
    static class Probe {
        @GetMapping("/api/v1/probe") String get() { return "NGHIEP-VU"; }
        @PostMapping("/api/v1/probe") String post() { return "NGHIEP-VU"; }
        @GetMapping("/api/v1/probe/{a}/{b}/{c}") String deep() { return "NGHIEP-VU"; }
        @GetMapping("/api/v1/license/status") String status() { return "MO"; }
        @GetMapping("/api/v1/app/ping") String ping() { return "MO"; }
        @GetMapping("/trang") String page() { return "TRANG"; }
    }

    @BeforeAll
    static void start() {
        ctx = (ServletWebServerApplicationContext) new SpringApplication(App.class).run("--server.port=0", "--server.address=127.0.0.1",
                "--spring.main.banner-mode=off", "--logging.level.root=ERROR");
        port = ctx.getWebServer().getPort();
    }

    @AfterAll
    static void stop() {
        ctx.close();
    }

    @BeforeEach
    void locked() {
        reset(license, scripts);
        when(license.allowedCached()).thenReturn(false);
    }

    static String raw(String method, String path, String... headers) throws IOException {
        StringBuilder b = new StringBuilder(method + " " + path + " HTTP/1.1\r\nConnection: close\r\n");
        boolean host = false;
        for (String h : headers) {
            b.append(h).append("\r\n");
            host |= h.startsWith("Host:");
        }
        if (!host) b.append("Host: 127.0.0.1:").append(port).append("\r\n");
        if (method.equals("POST")) b.append("Content-Length: 0\r\n");
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(10_000);
            s.getOutputStream().write(b.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1));
            s.getOutputStream().flush();
            return new String(s.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static int code(String response) {
        return Integer.parseInt(response.split(" ")[1]);
    }

    static final String[] ODD = {"/%61pi/v1/probe", "/ap%69/v1/probe", "/api;x=1/v1/probe", "/;/api/v1/probe", "//api/v1/probe",
            "/x/../api/v1/probe", "/api/v1/license/../probe", "/api/v1/license/..;/probe", "/api/v1/app/%2e%2e/probe",
            "/api/v1/app;a/../probe", "/api/v1/probe/../license/status", "/api/v1/probe/../../v1/app", "/api/v1/probe;/license/",
            "/./api/v1/probe", "/api/./v1/probe"};

    @Test
    void lockedAppNeverServesBusinessApiWhateverTheSpelling() throws Exception {
        String plain = raw("GET", "/api/v1/probe");
        assertEquals(403, code(plain));
        assertTrue(plain.contains("NEED_LICENSE"));
        for (String p : ODD) {
            String r = raw("GET", p);
            assertFalse(r.contains("NGHIEP-VU"), p + " → " + r);
        }
    }

    @Test
    void loginAndShellStayOpenWhileLocked() throws Exception {
        assertTrue(raw("GET", "/api/v1/license/status").contains("MO"));
        assertTrue(raw("GET", "/api/v1/app/ping").contains("MO"));
        assertTrue(raw("GET", "/trang").contains("TRANG"));
        when(license.allowedCached()).thenReturn(true);
        assertTrue(raw("GET", "/api/v1/probe").contains("NGHIEP-VU"));
    }

    @Test
    void foreignOriginIsRefusedWhateverTheSpelling() throws Exception {
        when(license.allowedCached()).thenReturn(true);
        assertTrue(raw("POST", "/api/v1/probe").contains("NGHIEP-VU"));
        assertTrue(raw("POST", "/api/v1/probe", "Origin: http://127.0.0.1:" + port).contains("NGHIEP-VU"));
        assertEquals(403, code(raw("POST", "/api/v1/probe", "Origin: https://trang-la.example")));
        for (String p : ODD) assertFalse(raw("POST", p, "Origin: https://trang-la.example").contains("NGHIEP-VU"), p);
    }

    @Test
    void listCacheIsForgottenAndCacheHeadersFollowTheRealPath() throws Exception {
        when(license.allowedCached()).thenReturn(true);
        raw("GET", "/api/v1/probe");
        verify(scripts, never()).forgetListCache(null);
        assertNotEquals(404, code(raw("POST", "/%61pi/v1/probe")));
        verify(scripts).forgetListCache(null);
        assertTrue(raw("GET", "/trang").contains("no-store"));
        assertFalse(raw("GET", "/assets/../trang").contains("immutable"));
        assertFalse(raw("GET", "/assets/..;/trang").contains("immutable"));
    }

    @Test
    void onlyThisMachinesHostNamesAreServed() throws Exception {
        when(license.allowedCached()).thenReturn(true);
        for (String h : new String[] {"127.0.0.1:" + port, "localhost:" + port, "LOCALHOST", "[::1]:" + port}) {
            assertTrue(raw("GET", "/api/v1/probe", "Host: " + h).contains("NGHIEP-VU"), h);
        }
        for (String h : new String[] {"trang-la.example:" + port, "127.0.0.1.trang-la.example", "localhost.trang-la.example:" + port,
                "192.168.1.5:" + port, "127.0.0.1@trang-la.example", ""}) {
            for (String p : new String[] {"/api/v1/probe", "/api/v1/license/status", "/api/v1/app/ping", "/trang"}) {
                String r = raw("GET", p, "Host: " + h);
                assertFalse(r.contains("NGHIEP-VU") || r.contains("MO") || r.contains("TRANG"), h + p + " → " + r);
            }
        }
        // giao diện dev: Vite (cổng khác) chuyển tiếp, Host là của backend còn Origin là trang dev
        assertTrue(raw("POST", "/api/v1/probe", "Origin: http://localhost:5183").contains("NGHIEP-VU"));
    }
}
