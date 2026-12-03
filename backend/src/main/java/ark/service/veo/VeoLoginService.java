package ark.service.veo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.openqa.selenium.chrome.ChromeDriver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import ark.exception.GlobalExceptionHandler;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Đăng nhập Google bằng Chrome để lấy cookie (bước 8 kế hoạch 2.0, thay "Mở Chrome" / đồng bộ cookie của Vidora):
 * mỗi tài khoản một hồ sơ Chrome riêng (giữ đăng nhập cho lần sau). Người dùng đăng nhập trong cửa sổ Chrome;
 * khi trang Flow mở được với cookie đăng nhập, app đọc cookie *.google.com, lưu, kiểm tra tài khoản rồi đóng Chrome.
 * Hồ sơ đã đăng nhập từ trước → lấy cookie mới ngay (làm mới cookie hết hạn).
 */
@Slf4j
@Service
public class VeoLoginService {
    private static final long TIMEOUT_MS = 15 * 60_000;

    private final Path profilesDir;
    private final String flowUrl;
    private final VeoCookieStore cookies;
    private final FlowSessionService sessions;
    private final VeoAccountService accounts;
    private final VeoSettings settings;
    private final Map<Long, Login> logins = new ConcurrentHashMap<>();

    public VeoLoginService(@Value("${app.veo-dir:#{systemProperties['user.home']}/.studio-tool/veo}") String veoDir,
                           @Value("${app.flow-base-url:https://flow.google.com}") String flowBaseUrl, VeoCookieStore cookies,
                           FlowSessionService sessions, VeoAccountService accounts, VeoSettings settings) {
        this.profilesDir = Path.of(veoDir).resolve("chrome-accounts");
        this.flowUrl = flowBaseUrl.replaceAll("/+$", "") + "/";
        this.cookies = cookies;
        this.sessions = sessions;
        this.accounts = accounts;
        this.settings = settings;
    }

    final class Login {
        volatile String state = "Đang mở Chrome…";
        volatile boolean done;
        volatile ChromeDriver driver;
        final Instant started = Instant.now();
    }

    /** Mở Chrome đăng nhập cho tài khoản (đang mở thì thôi). */
    public Map<String, Object> start(Long accountId) {
        accounts.account(accountId); // báo lỗi nếu không có
        Login cur = logins.get(accountId);
        if (cur != null && !cur.done) return status(accountId);
        Login l = new Login();
        logins.put(accountId, l);
        Thread t = new Thread(() -> run(accountId, l), "veo-login-" + accountId);
        t.setDaemon(true);
        t.start();
        return status(accountId);
    }

    private void run(Long accountId, Login l) {
        try {
            l.driver = ChromeLauncher.open(profilesDir.resolve(String.valueOf(accountId)), settings.proxy(), 120, 60);
            l.driver.get(flowUrl);
            l.state = "Đăng nhập Google trong cửa sổ Chrome vừa mở (đăng nhập xong app tự lấy cookie)";
            long t0 = System.currentTimeMillis();
            while (System.currentTimeMillis() - t0 < TIMEOUT_MS) {
                Thread.sleep(2000);
                String url;
                try {
                    url = l.driver.getCurrentUrl();
                } catch (Exception closed) {
                    l.state = "Đã đóng Chrome trước khi đăng nhập xong";
                    return;
                }
                if (url == null || !url.startsWith(flowUrl.replaceAll("/$", "")) ) continue;
                String cookie = googleCookies(l.driver);
                if (cookie == null) continue;
                cookies.put(accountId, cookie);
                sessions.forget(accountId);
                l.state = "Đã lấy cookie – đang kiểm tra tài khoản…";
                var d = sessions.check(accountId);
                if (d.status() == ark.entity.VeoAccount.Status.ACTIVE) {
                    l.state = "Đăng nhập xong – còn " + d.credits() + " credit";
                    return;
                }
                l.state = "Có cookie nhưng Flow chưa nhận (" + d.lastError() + ") – tiếp tục chờ đăng nhập";
            }
            l.state = "Hết 15 phút chờ đăng nhập";
        } catch (Exception e) {
            l.state = "Lỗi mở Chrome: " + GlobalExceptionHandler.describe(e)
                    + " – cần cài Google Chrome; tắt cửa sổ Chrome đang dùng hồ sơ này rồi thử lại";
            log.warn("Veo login {}: {}", accountId, e.getMessage());
        } finally {
            l.done = true;
            ChromeLauncher.quietQuit(l.driver);
            l.driver = null;
        }
    }

    /**
     * Cookie gửi cho flow.google.com: mọi cookie miền google.com / flow.google.com trong Chrome.
     * null nếu chưa đăng nhập (chưa có SID / __Secure-1PSID).
     */
    @SuppressWarnings("unchecked")
    static String googleCookies(ChromeDriver d) {
        Map<String, Object> r = d.executeCdpCommand("Network.getAllCookies", Map.of());
        List<Map<String, Object>> all = (List<Map<String, Object>>) r.getOrDefault("cookies", List.of());
        return cookieHeader(all);
    }

    /** Ghép cookie (danh sách {name, value, domain}) thành header Cookie cho flow.google.com. */
    static String cookieHeader(List<Map<String, Object>> all) {
        Map<String, String> picked = new LinkedHashMap<>();
        boolean loggedIn = false;
        for (Map<String, Object> c : all) {
            String domain = String.valueOf(c.get("domain")).toLowerCase();
            if (!(domain.equals(".google.com") || domain.equals("google.com") || domain.endsWith("flow.google.com"))) continue;
            String name = String.valueOf(c.get("name"));
            String value = String.valueOf(c.get("value"));
            if (name.isEmpty() || value.isEmpty()) continue;
            picked.put(name, value);
            if (name.equals("SID") || name.equals("__Secure-1PSID")) loggedIn = true;
        }
        if (!loggedIn) return null;
        StringBuilder sb = new StringBuilder();
        picked.forEach((k, v) -> sb.append(sb.length() > 0 ? "; " : "").append(k).append('=').append(v));
        return sb.toString();
    }

    public Map<String, Object> status(Long accountId) {
        Login l = logins.get(accountId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("active", l != null && !l.done);
        m.put("state", l == null ? null : l.state);
        if (l != null) m.put("started", l.started.toString());
        return m;
    }

    /** Đóng Chrome đăng nhập đang mở. */
    public void cancel(Long accountId) {
        Login l = logins.get(accountId);
        if (l != null) {
            ChromeLauncher.quietQuit(l.driver);
            l.state = "Đã huỷ";
            l.done = true;
        }
    }

    @PreDestroy
    void closeAll() {
        logins.values().forEach(l -> ChromeLauncher.quietQuit(l.driver));
    }
}
