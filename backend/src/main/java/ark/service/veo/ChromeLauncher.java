package ark.service.veo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

/**
 * Mở Chrome thật bằng Selenium (Selenium Manager tự tải chromedriver đúng phiên bản Chrome trên máy), với các tuỳ chọn
 * giống Vidora (seleniumTokenFetcher.js): hồ sơ riêng, tắt dấu hiệu tự động hoá, tiếng Việt, cửa sổ 1200×850.
 */
public final class ChromeLauncher {
    private ChromeLauncher() {}

    /** Script chạy trước mọi trang: giấu navigator.webdriver và giữ lại hàm grecaptcha.enterprise.execute thật của trang. */
    static final String PRELOAD = """
            (function() {
              try { Object.defineProperty(navigator, 'webdriver', { get: () => undefined }); } catch (_) {}
              window.__flow_real_execute = null;
              let _g;
              Object.defineProperty(window, 'grecaptcha', { configurable: true, enumerable: true,
                get() { return _g; },
                set(g) { _g = g; if (!g) return; let _e = g.enterprise;
                  Object.defineProperty(g, 'enterprise', { configurable: true, enumerable: true,
                    get() { return _e; },
                    set(e) { _e = e; if (!e) return; let _x = e.execute;
                      if (typeof _x === 'function' && !window.__flow_real_execute) window.__flow_real_execute = _x.bind(e);
                      Object.defineProperty(e, 'execute', { configurable: true, enumerable: true,
                        get() { return window.__flow_real_execute || _x; },
                        set(fn) { if (typeof fn === 'function' && !window.__flow_real_execute
                                      && !fn.toString().includes('extension_hijack_detected')) window.__flow_real_execute = fn.bind(e);
                                  _x = fn; } }); } }); } });
            })();
            """;

    /**
     * @param profileDir thư mục hồ sơ Chrome (giữ đăng nhập / cookie giữa các lần mở)
     * @param proxy      "host:port" hoặc null
     * @param x          vị trí cửa sổ (để nhiều Chrome không chồng lên nhau)
     */
    public static ChromeDriver open(Path profileDir, String proxy, int x, int y) throws Exception {
        Files.createDirectories(profileDir);
        try {
            return start(profileDir, proxy, x, y);
        } catch (org.openqa.selenium.SessionNotCreatedException e) {
            // Chrome cũ (app trước bị tắt ngang) còn giữ hồ sơ → đóng nó rồi mở lại
            if (killProfile(profileDir) == 0) throw e;
            Thread.sleep(1500);
            return start(profileDir, proxy, x, y);
        }
    }

    /** Đóng các chrome.exe có thư mục hồ sơ nằm trong thư mục này (Windows, mọi hồ sơ con). Trả về số tiến trình đã đóng. */
    static int killStale(Path profileDir) {
        String dir = profileDir.toAbsolutePath().toString().replace("'", "''");
        return runKill("$_.CommandLine -like '*" + dir + "*'");
    }

    /**
     * Chỉ đóng Chrome dùng ĐÚNG hồ sơ này (25/12/2026): so kiểu "có chứa" thì hồ sơ muse-chrome khớp cả muse-chrome-5,
     * chrome-accounts/1 khớp cả chrome-accounts/12 → mở Chrome tài khoản này tắt luôn Chrome đang tạo video của tài khoản khác.
     */
    public static int killProfile(Path profileDir) {
        String dir = profileDir.toAbsolutePath().normalize().toString().replace("'", "''");
        return runKill("$_.CommandLine -match ('--user-data-dir=\"?' + [regex]::Escape('" + dir + "') + '" + PROFILE_TAIL + "')");
    }

    /** Sau đường dẫn hồ sơ: có thể có \ cuối, dấu " đóng, rồi khoảng trắng / hết dòng – không được là ký tự tên thư mục. */
    static final String PROFILE_TAIL = "\\\\?\"?(\\s|$)";

    /** Biểu thức Java tương ứng (để test). */
    static java.util.regex.Pattern profilePattern(Path profileDir) {
        return java.util.regex.Pattern.compile("--user-data-dir=\"?"
                + java.util.regex.Pattern.quote(profileDir.toAbsolutePath().normalize().toString()) + PROFILE_TAIL);
    }

    /** Đóng cửa sổ giao diện của app (Edge / Chrome chạy bằng đúng hồ sơ này). */
    public static int killWindow(Path profileDir) {
        String dir = profileDir.toAbsolutePath().normalize().toString().replace("'", "''");
        return runKill("$_.CommandLine -match ('--user-data-dir=\"?' + [regex]::Escape('" + dir + "') + '" + PROFILE_TAIL + "')",
                "name='msedge.exe' or name='chrome.exe'");
    }

    private static int runKill(String where) {
        return runKill(where, "name='chrome.exe'");
    }

    private static int runKill(String where, String processes) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return 0;
        String ps = "$n=0; Get-CimInstance Win32_Process -Filter \"" + processes + "\" | Where-Object { " + where
                + " } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue; $n++ }; $n";
        try {
            String encoded = java.util.Base64.getEncoder().encodeToString(ps.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start(); // stderr có CLIXML tiến trình → làm sai số đếm
            String out = new String(p.getInputStream().readAllBytes()).trim();
            p.waitFor();
            String last = out.isEmpty() ? "0" : out.substring(out.lastIndexOf('\n') + 1).trim();
            return last.matches("\\d+") ? Integer.parseInt(last) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static ChromeDriver start(Path profileDir, String proxy, int x, int y) {
        ChromeOptions o = new ChromeOptions();
        o.addArguments("--user-data-dir=" + profileDir.toAbsolutePath(), "--profile-directory=Default",
                "--disable-blink-features=AutomationControlled", "--no-first-run", "--no-default-browser-check",
                "--disable-search-engine-choice-screen",
                "--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4",
                "--disable-session-crashed-bubble", "--hide-crash-restore-bubble", "--password-store=basic",
                "--lang=vi-VN,vi,en-US,en", "--window-size=1200,850", "--window-position=" + x + "," + y);
        if (proxy != null && !proxy.isBlank()) o.addArguments("--proxy-server=http://" + proxy, "--proxy-bypass-list=<-loopback>");
        o.setExperimentalOption("excludeSwitches", List.of("enable-automation", "enable-logging"));
        ChromeDriver d = new ChromeDriver(o);
        d.manage().timeouts().scriptTimeout(Duration.ofSeconds(30)).pageLoadTimeout(Duration.ofSeconds(60));
        d.executeCdpCommand("Page.addScriptToEvaluateOnNewDocument", Map.of("source", PRELOAD));
        return d;
    }

    public static void quietQuit(ChromeDriver d) {
        if (d == null) return;
        try {
            d.quit();
        } catch (Exception ignored) {
            // Chrome đã tắt
        }
    }
}
