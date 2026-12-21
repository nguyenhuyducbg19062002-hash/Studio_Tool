package ark.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.integration.byteplus.Json;
import ark.service.veo.ChromeCdp;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Muse (muse.ai) – tạo video bằng các tài khoản Muse của người dùng.
 *
 * <p>Muse không có API: tin nhắn đi qua WebSocket mã hoá (Noise) tới hạ tầng Meta AI, nên app không gửi thẳng được. Mỗi tài
 * khoản Muse một Chrome hồ sơ riêng ({@link MuseAccounts#profileDir}: đăng nhập + extension VPN Mỹ riêng). Với mỗi clip app
 * chọn tài khoản còn lượt (mỗi tài khoản chỉ tạo được ~5 video/tuần), mở đoạn chat phụ mới (muse.ai/thread/new) → gắn ảnh tham
 * chiếu → dán prompt → chờ video .mp4 → đọc blob video → ghi file. Muse báo hết lượt → khoá tài khoản, gửi lại bằng tài khoản khác.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MuseService {
    public static final String HOME = "https://muse.ai/";
    public static final String NEW_THREAD = "https://muse.ai/thread/new";
    /** Chờ tối đa cho một clip (Muse làm bản 25s mất ~5 phút). */
    private static final long MAX_WAIT_MS = 30 * 60_000L;
    /** Đã có video nhưng ngắn hơn yêu cầu (bản nháp) → chờ thêm bản đầy đủ tối đa chừng này. */
    private static final long DRAFT_GRACE_MS = 12 * 60_000L;
    /** Không thấy video sau chừng này → nhắc Muse làm luôn (một lần). */
    private static final long NUDGE_AFTER_MS = 4 * 60_000L;
    private static final int CHUNK = 2 * 1024 * 1024;

    private final Config config;
    private final MuseAccounts accounts;
    /** Chrome của từng tài khoản (id → Chrome). */
    private final Map<String, ChromeCdp> chromes = new ConcurrentHashMap<>();
    /** Số clip đang chạy trên từng tài khoản. */
    private final Map<String, Integer> inFlight = new HashMap<>();

    // ---------- Chrome theo tài khoản ----------

    /** Chrome của tài khoản (gắn vào Chrome đang mở với hồ sơ đó, không có thì mở mới). */
    public ChromeCdp browser(String acct) throws Exception {
        synchronized (chromes) {
            ChromeCdp c = chromes.get(acct);
            if (c != null && c.alive()) return c;
            Path dir = MuseAccounts.profileDir(acct);
            ChromeCdp attached = ChromeCdp.attach(dir); // Chrome người dùng đang mở (đăng nhập / extension VPN)
            if (attached != null) {
                chromes.put(acct, attached);
                return attached;
            }
            try {
                c = ChromeCdp.launch(dir, HOME, proxyArg(acct), true, false);
                chromes.put(acct, c);
                return c;
            } catch (IllegalStateException e) {
                // Chrome tự khởi động lại thành tiến trình mới (hồ sơ mới / có extension): tiến trình mới vẫn ghi cổng DevTools
                log.info("Chrome Muse {} tự khởi động lại ({}), gắn vào tiến trình mới", acct, e.getMessage());
                for (int i = 0; i < 30; i++) {
                    Thread.sleep(500);
                    attached = ChromeCdp.attach(dir);
                    if (attached != null) {
                        chromes.put(acct, attached);
                        return attached;
                    }
                }
                throw e;
            }
        }
    }

    /** Proxy cho Chrome của tài khoản: proxy riêng (qua cổng chuyển tiếp nếu có mật khẩu), không có thì proxy chung. */
    private String proxyArg(String acct) throws IOException {
        MuseAccounts.Account a = accounts.get(acct);
        if (a != null && a.proxy != null && !a.proxy.isBlank()) {
            String arg = MuseProxyRelay.chromeArg(a.proxy);
            if (arg == null) throw new IOException("Proxy của " + a.name + " sai dạng: " + a.proxy + " (cần host:cổng hoặc host:cổng:user:pass)");
            return arg;
        }
        return config.museProxy();
    }

    /** Tài khoản có proxy riêng (thì không dùng Urban VPN). */
    public boolean hasProxy(String acct) {
        MuseAccounts.Account a = accounts.get(acct);
        return a != null && a.proxy != null && !a.proxy.isBlank();
    }

    /**
     * Tự làm hết cho một tài khoản, đúng thứ tự: (1) có proxy riêng thì mở Chrome qua proxy; không thì cài Urban VPN (chép từ hồ
     * sơ mẫu) và bật nối US; (2) kiểm IP; (3) đăng nhập bằng cookie hoặc email + mã OTP (app tự đọc mã từ link hộp thư).
     * Đã đăng nhập rồi thì bỏ qua bước 3. Trả từng bước để giao diện hiện.
     */
    public Map<String, Object> setup(String acct) throws Exception {
        Map<String, Object> r = new LinkedHashMap<>();
        MuseAccounts.Account a = accounts.get(acct);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản Muse " + acct);
        String label = a.name != null ? a.name : acct;
        List<String> steps = new ArrayList<>();
        boolean netOk;
        if (hasProxy(acct)) {
            closeBrowser(acct); // Chrome đang mở không qua proxy → mở lại để nhận proxy
            Thread.sleep(800);
            browser(acct);
            String c;
            String tab = openTab(acct, "about:blank");
            try (ChromeCdp.Session s = page(acct, tab)) {
                c = exitCountry(acct, s, steps::add, label);
            } finally {
                closeTarget(acct, tab);
            }
            String want = config.museCountry();
            netOk = c != null && (want.isEmpty() || want.equalsIgnoreCase(c));
            steps.add(c == null ? "Proxy " + MuseProxyRelay.parse(a.proxy).display() + ": không ra được mạng (proxy chết / sai mật khẩu?)"
                    : "Proxy " + MuseProxyRelay.parse(a.proxy).display() + ": IP " + (a.ip != null ? a.ip : "?") + " (" + c + ")"
                    + (netOk ? "" : " – không phải " + want + ", Muse sẽ chặn"));
        } else {
            if (!hasVpnExtension(acct)) {
                Map<String, Object> v = installVpn(acct);
                if (!Boolean.TRUE.equals(v.get("vpnInstalled"))) {
                    steps.add("Chưa cài được Urban VPN: " + v.getOrDefault("vpnHint", "không rõ lý do"));
                    r.put("steps", steps);
                    r.put("ok", false);
                    return r;
                }
                steps.add("Đã cài Urban VPN");
            }
            netOk = connectVpn(acct);
            MuseAccounts.Account now = accounts.get(acct);
            steps.add(netOk ? "Đã bật VPN US" + (now != null && now.ip != null ? " – IP " + now.ip + (now.ipCountry != null ? " (" + now.ipCountry + ")" : "") : "")
                    : "Chưa bật được VPN US – mở Chrome tài khoản này bấm nút Urban VPN một lần");
        }
        a = accounts.get(acct);
        boolean logged = a.cookieApplied && Boolean.TRUE.equals(safeLoggedIn(acct));
        if (!logged) {
            boolean byCookie = a.cookie != null && !a.cookie.isBlank();
            boolean byOtp = a.email != null && !a.email.isBlank() && a.otpUrl != null && !a.otpUrl.isBlank();
            if (!byCookie && !byOtp) {
                steps.add("Không có cookie / email + link OTP – đăng nhập tay trong Chrome");
            } else {
                try {
                    logged = byCookie ? applyCookie(acct, a.cookie) : loginWithOtp(acct, a.email, a.otpUrl);
                } catch (Exception e) {
                    steps.add("Lỗi đăng nhập: " + ark.exception.GlobalExceptionHandler.describe(e));
                }
                accounts.setCookieApplied(acct, logged, logged ? null : "Đăng nhập chưa được – bấm Tự làm lại");
                steps.add(logged ? "Đã đăng nhập" + (byCookie ? " (cookie)" : " (tự nhập mã OTP)") : "Đăng nhập chưa xong");
            }
        } else {
            steps.add("Đã đăng nhập sẵn");
        }
        if (logged && hasSharedIp(acct)) steps.add("⚠ Trùng IP với tài khoản khác");
        log.info("Muse tự làm {}: {}", label, steps);
        r.put("steps", steps);
        r.put("ok", logged && netOk);
        return r;
    }

    private Boolean safeLoggedIn(String acct) {
        try {
            return running(acct) ? loggedIn(acct) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean hasSharedIp(String acct) {
        MuseAccounts.Account a = accounts.get(acct);
        if (a == null || a.ip == null) return false;
        for (MuseAccounts.Account o : accounts.all())
            if (!o.id.equals(a.id) && a.ip.equals(o.ip) && Math.abs(a.ipAt - o.ipAt) < 6 * 3_600_000L) return true;
        return false;
    }

    private boolean running(String acct) {
        ChromeCdp c = chromes.get(acct);
        if (c != null && c.alive()) return true;
        return ChromeCdp.attach(MuseAccounts.profileDir(acct)) != null;
    }

    /** Mở Chrome của tài khoản cho người dùng đăng nhập; hồ sơ mới thì mở kèm trang cài Urban VPN. */
    public void openForLogin(String acct) throws Exception {
        boolean fresh = !Files.isDirectory(MuseAccounts.profileDir(acct).resolve("Default"));
        if (fresh) cloneVpn(acct); // hồ sơ mới: tự cài Urban VPN trước
        fresh = !Files.isDirectory(MuseAccounts.profileDir(acct).resolve("Default")); // tính lại sau khi chép
        boolean wasRunning = running(acct);
        ChromeCdp c = browser(acct);
        try (ChromeCdp.Session b = c.browser()) {
            if (wasRunning) b.send("Target.createTarget", Map.of("url", HOME));
            if (fresh) b.send("Target.createTarget", Map.of("url", URBAN_VPN_STORE));
        }
    }

    /** Trang Chrome Web Store của Urban VPN (extension người dùng dùng để có IP Mỹ). */
    public static final String URBAN_VPN_STORE = "https://chromewebstore.google.com/detail/eppiocemhmnlbhjplcgkofciiegomcon";

    /** Đã cài Urban VPN trong hồ sơ Chrome của tài khoản chưa (thư mục extension eppi… trong Default/Extensions). */
    public boolean hasVpnExtension(String acct) {
        return Files.isDirectory(MuseAccounts.profileDir(acct).resolve("Default").resolve("Extensions")
                .resolve("eppiocemhmnlbhjplcgkofciiegomcon"));
    }

    /** Các phần của hồ sơ Chrome cần chép để mang theo Urban VPN (+ cấu hình nước US). */
    private static final String[] VPN_PARTS = {"Local State", "Default/Extensions", "Default/Local Extension Settings",
            "Default/Secure Preferences", "Default/Preferences"};

    private static final String VPN_EXT = "eppiocemhmnlbhjplcgkofciiegomcon";

    /** Hồ sơ Chrome đã cài Urban VPN để làm mẫu chép: ưu tiên tài khoản đã đăng ký, rồi mọi hồ sơ muse-chrome* trên đĩa. */
    private Path vpnTemplateDir(String exceptAcct) {
        Path exceptDir = MuseAccounts.profileDir(exceptAcct);
        for (MuseAccounts.Account a : accounts.all()) if (!a.id.equals(exceptAcct) && hasVpnExtension(a.id)) return MuseAccounts.profileDir(a.id);
        Path base = Path.of(System.getProperty("user.home"), ".studio-tool");
        try (java.util.stream.Stream<Path> s = Files.list(base)) {
            for (java.util.Iterator<Path> it = s.iterator(); it.hasNext();) {
                Path p = it.next();
                String n = p.getFileName().toString();
                if ((n.equals("muse-chrome") || n.startsWith("muse-chrome-")) && !p.equals(exceptDir)
                        && Files.isDirectory(p.resolve("Default").resolve("Extensions").resolve(VPN_EXT))) return p;
            }
        } catch (IOException ignored) {
            // không liệt kê được
        }
        return null;
    }

    /** Đóng êm Chrome đang mở hồ sơ {@code dir} (để chép LevelDB không bị khoá). */
    private static void closeProfile(Path dir) {
        ChromeCdp c = ChromeCdp.attach(dir);
        if (c != null) c.close();
    }

    /**
     * Tự cài Urban VPN cho hồ sơ MỚI của tài khoản bằng cách chép từ một hồ sơ đã cài (bỏ bước "Thêm vào Chrome").
     * Chỉ chép vào hồ sơ chưa dùng (chưa có Default) để không làm mất đăng nhập của hồ sơ đang có. Best-effort.
     *
     * @return true nếu sau khi xong hồ sơ đã có Urban VPN
     */
    public boolean cloneVpn(String acct) {
        try {
            if (hasVpnExtension(acct)) return true;
            Path dst = MuseAccounts.profileDir(acct);
            if (Files.isDirectory(dst.resolve("Default"))) return false; // hồ sơ đã dùng → không đụng (cài tay)
            Path src = vpnTemplateDir(acct);
            if (src == null) return false; // chưa có hồ sơ mẫu nào cài VPN
            closeBrowser(acct);
            closeProfile(src); // đóng Chrome mẫu để chép LevelDB không bị khoá
            Thread.sleep(1200);
            for (String rel : VPN_PARTS) copyTree(src.resolve(rel.replace("/", java.io.File.separator)), dst.resolve(rel.replace("/", java.io.File.separator)));
            boolean ok = hasVpnExtension(acct);
            log.info("Chép Urban VPN cho {} từ {}: {}", acct, src.getFileName(), ok ? "xong" : "chưa thấy ext");
            return ok;
        } catch (Exception e) {
            log.warn("Chép VPN cho {} lỗi: {}", acct, e.toString());
            return false;
        }
    }

    /**
     * Cài Urban VPN cho tài khoản. Hồ sơ mới trống → chép thẳng. Hồ sơ đã đăng nhập → tạo lại hồ sơ có VPN rồi đăng nhập lại
     * (cookie hoặc OTP). Trả {vpnInstalled, loggedIn?, vpnHint?}.
     */
    public Map<String, Object> installVpn(String acct) throws Exception {
        Map<String, Object> r = new LinkedHashMap<>();
        if (hasVpnExtension(acct)) {
            r.put("vpnInstalled", true);
            return r;
        }
        if (vpnTemplateDir(acct) == null) {
            r.put("vpnInstalled", false);
            r.put("vpnHint", "Chưa có hồ sơ nào cài Urban VPN để làm mẫu – mở Chrome một tài khoản, cài Urban VPN (chọn US) rồi thử lại.");
            return r;
        }
        MuseAccounts.Account a = accounts.get(acct);
        Path dir = MuseAccounts.profileDir(acct);
        boolean used = Files.isDirectory(dir.resolve("Default"));
        boolean canRelogin = a != null && ((a.cookie != null && !a.cookie.isBlank()) || (a.email != null && a.otpUrl != null && !a.otpUrl.isBlank()));
        if (used && !canRelogin) {
            r.put("vpnInstalled", false);
            r.put("vpnHint", "Hồ sơ đã đăng nhập nhưng không có cookie / email+OTP để đăng nhập lại – mở Chrome tài khoản này cài Urban VPN bằng tay.");
            return r;
        }
        if (used) { // tạo lại hồ sơ: xoá hồ sơ cũ (sẽ đăng nhập lại sau khi có VPN)
            closeBrowser(acct);
            Thread.sleep(1000);
            deleteDir(dir);
        }
        boolean cloned = cloneVpn(acct);
        r.put("vpnInstalled", cloned);
        if (cloned && used) {
            boolean ok;
            if (a.cookie != null && !a.cookie.isBlank()) ok = applyCookie(acct, a.cookie);
            else ok = loginWithOtp(acct, a.email, a.otpUrl);
            accounts.setCookieApplied(acct, ok, ok ? null : "Cài VPN xong nhưng đăng nhập lại chưa được – bấm Đăng nhập lại");
            r.put("loggedIn", ok);
        }
        return r;
    }

    private static void deleteDir(Path dir) {
        if (!Files.exists(dir)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // file đang bị khoá, bỏ qua
                }
            });
        } catch (IOException e) {
            log.debug("deleteDir {}: {}", dir, e.toString());
        }
    }

    private static void copyTree(Path src, Path dst) throws IOException {
        if (!Files.exists(src)) return;
        if (Files.isDirectory(src)) {
            try (java.util.stream.Stream<Path> walk = Files.walk(src)) {
                for (java.util.Iterator<Path> it = walk.iterator(); it.hasNext();) {
                    Path p = it.next();
                    Path target = dst.resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } else {
            Files.createDirectories(dst.getParent());
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Trang popup của Urban VPN (có nút nối). */
    private static final String VPN_POPUP = "chrome-extension://" + VPN_EXT + "/popup/index.html";

    /** Quốc gia IP hiện tại của hồ sơ (qua extension) đọc từ một session bất kỳ của hồ sơ đó. */
    private static boolean egressIs(ChromeCdp.Session s, String want) {
        try {
            Object c = s.evalStrict("fetch('https://ipinfo.io/json', {cache: 'no-store'}).then(r => r.json()).then(j => j.country || '').catch(() => '')", 20);
            return want.equalsIgnoreCase(String.valueOf(c));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Bật Urban VPN (nối US) cho tài khoản: mở popup extension, bấm nút nối, chờ IP đúng nước (mặc định US).
     *
     * @return true nếu IP đã là nước cần (US)
     */
    public boolean connectVpn(String acct) throws Exception {
        String want = config.museCountry();
        if (want.isEmpty()) want = "US";
        if (!hasVpnExtension(acct)) return false;
        browser(acct);
        String tab = null;
        try {
            tab = openTab(acct, VPN_POPUP);
            try (ChromeCdp.Session s = page(acct, tab)) {
                keepActive(s);
                if (egressIs(s, want)) { noteIp(acct, s); return true; } // đã nối sẵn
                waitEval(s, "document.querySelector('.play-button')", 20_000);
                for (int k = 0; k < 4; k++) {
                    String st = String.valueOf(s.eval("(document.querySelector('.connection-state__status-text') || {}).textContent"));
                    if (st == null || st.isBlank() || st.equalsIgnoreCase("Not connected")) {
                        s.eval("document.querySelector('.play-button') && document.querySelector('.play-button').click()");
                    }
                    long end = System.currentTimeMillis() + 15_000L;
                    while (System.currentTimeMillis() < end) {
                        if (egressIs(s, want)) { noteIp(acct, s); return true; }
                        Thread.sleep(2500);
                    }
                }
                boolean ok = egressIs(s, want);
                if (ok) noteIp(acct, s);
                return ok;
            }
        } finally {
            closeTarget(acct, tab);
        }
    }

    /** Bật VPN cho mọi tài khoản đã có extension; trả [số nối được, tổng thử]. */
    public int[] connectVpnAll(Consumer<String> say) throws Exception {
        int ok = 0, total = 0;
        for (MuseAccounts.Account a : accounts.all()) {
            if (!a.enabled || !hasVpnExtension(a.id)) continue;
            total++;
            say.accept("Đang bật VPN cho " + a.name + "…");
            try {
                if (connectVpn(a.id)) ok++;
            } catch (Exception e) {
                log.warn("Bật VPN {} lỗi: {}", a.id, e.toString());
            }
        }
        return new int[] {ok, total};
    }

    /** Mở Chrome của mọi tài khoản bật để người dùng cài Urban VPN; trả số cửa sổ đã mở. */
    public int openAllForVpn() throws Exception {
        int n = 0;
        for (MuseAccounts.Account a : accounts.all()) {
            if (!a.enabled) continue;
            openForLogin(a.id);
            n++;
        }
        return n;
    }

    /**
     * Đăng nhập tài khoản bằng cookie phiên (bên bán cấp, vd hatch_sess=…): chèn cookie vào hồ sơ Chrome riêng của tài khoản
     * rồi mở muse.ai; có ô nhắn tin = đăng nhập được. Không nhập mật khẩu, không gọi dịch vụ ngoài.
     *
     * @return true nếu muse.ai nhận đăng nhập
     */
    public boolean applyCookie(String acct, String cookieStr) throws Exception {
        List<Map<String, Object>> cookies = parseCookies(cookieStr);
        if (cookies.isEmpty()) throw new IllegalArgumentException("Không đọc được cookie (cần chuỗi dạng hatch_sess=…)");
        cloneVpn(acct); // hồ sơ mới: tự cài Urban VPN trước khi mở
        ChromeCdp c = browser(acct);
        String tab = null;
        try {
            tab = openTab(acct, HOME);
            try (ChromeCdp.Session s = page(acct, tab)) {
                keepActive(s);
                s.send("Network.enable", Map.of());
                for (Map<String, Object> ck : cookies) s.send("Network.setCookie", ck);
                s.send("Page.navigate", Map.of("url", HOME), 30);
                boolean ok = waitComposer(s, 45_000) != null;
                if (ok) reloadMuseTabs(acct, tab); // các tab muse.ai mở từ trước (lúc chưa có cookie) → tải lại cho hiện đăng nhập
                return ok;
            }
        } finally {
            closeTarget(acct, tab);
        }
    }

    /** HTTP để đọc hộp thư tạm (link OTP bên bán cấp). */
    private static final java.net.http.HttpClient HTTP = java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(15)).build();

    /**
     * Đăng nhập tài khoản bằng email + mã OTP (loại tài khoản chỉ có email và link hộp thư tạm). Mở muse.ai → nhập email →
     * Muse gửi mã về hộp thư → app đọc mã từ link bên bán → nhập mã. Không mật khẩu, mã dùng một lần.
     */
    public boolean loginWithOtp(String acct, String email, String otpUrl) throws Exception {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Thiếu email để đăng nhập OTP");
        String inbox = inboxApi(otpUrl, email);
        if (inbox == null) throw new IllegalArgumentException("Link đọc OTP không hợp lệ (cần link hộp thư tạm bên bán gửi)");
        cloneVpn(acct); // hồ sơ mới: tự cài Urban VPN trước khi mở
        ChromeCdp c = browser(acct);
        String tab = null;
        try {
            tab = openTab(acct, HOME);
            try (ChromeCdp.Session s = page(acct, tab)) {
                keepActive(s);
                IOException last = null;
                for (int attempt = 1; attempt <= 3; attempt++) { // Muse hay báo "login session expired" → tải lại rồi làm lại
                    if (attempt > 1) {
                        s.send("Page.navigate", Map.of("url", HOME), 30);
                        Thread.sleep(3000);
                    }
                    try {
                        if (otpAttempt(acct, s, email, inbox)) {
                            reloadMuseTabs(acct, tab);
                            return true;
                        }
                        return false;
                    } catch (SessionExpired e) {
                        last = e;
                        log.info("Muse OTP {} lần {}: {} – tải lại trang", acct, attempt, e.getMessage());
                    }
                }
                throw last != null ? last : new IOException("Đăng nhập OTP không xong");
            }
        } finally {
            closeTarget(acct, tab);
        }
    }

    /** muse.ai báo phiên đăng nhập hết hạn, phải tải lại trang. */
    private static final class SessionExpired extends IOException {
        SessionExpired() {
            super("Muse: phiên đăng nhập hết hạn");
        }
    }

    /** Trang đăng nhập Muse báo hết phiên ("Your login session expired. Refresh the page…"). */
    private static final String EXPIRED_JS = "/login session (has )?expired|session (has )?expired|refresh the page to try again"
            + "|phiên (đăng nhập )?(đã )?hết hạn|tải lại trang/i.test(document.body.innerText)";

    /** Một lượt đăng nhập OTP; ném {@link SessionExpired} nếu Muse đòi tải lại. */
    private boolean otpAttempt(String acct, ChromeCdp.Session s, String email, String inbox) throws Exception {
        if (waitEval(s, "!!document.querySelector('textarea')", 8_000)) return true; // đã đăng nhập sẵn
        if (Boolean.TRUE.equals(s.eval(EXPIRED_JS))) throw new SessionExpired();
        if (!waitEval(s, "!!document.querySelector('input')", 40_000)) throw new IOException("Trang đăng nhập Muse không hiện ô email");
        // mail đã có TRƯỚC khi gửi email (mã cũ) – chụp trước khi bấm Continue: mail mã mới tới rất nhanh, chụp sau thì mã mới
        // bị coi là cũ và chờ hết 150s (21/12/2026: 2/10 tài khoản)
        java.util.Set<String> before = inboxIds(acct, inbox);
        // 1) nhập email rồi Continue
        s.eval("(() => { const i = document.querySelector('input[aria-label=\"Mobile number or email\"]') || document.querySelector('input[type=text]'); if (i) i.focus(); })()");
        type(s, email);
        Thread.sleep(600);
        clickByText(s, "continue");
        // 2) chờ ô nhập mã (hoặc báo hết phiên)
        String codeSel = "document.querySelector('input[aria-label=\"6-digit security code\"]') || [...document.querySelectorAll('input')].find(x => x.type !== 'checkbox' && x !== document.querySelector('input[aria-label=\"Mobile number or email\"]'))";
        long codeEnd = System.currentTimeMillis() + 40_000L;
        while (!Boolean.TRUE.equals(s.eval("!!(" + codeSel + ")"))) {
            if (Boolean.TRUE.equals(s.eval(EXPIRED_JS))) throw new SessionExpired();
            if (System.currentTimeMillis() > codeEnd) throw new IOException("Muse không chuyển sang bước nhập mã – email có thể sai hoặc bị chặn");
            Thread.sleep(800);
        }
        // 3) đọc mã OTP mới từ hộp thư
        String code = null;
        long end = System.currentTimeMillis() + 150_000L;
        while (System.currentTimeMillis() < end) {
            code = newOtp(acct, inbox, before);
            if (code != null) break;
            if (Boolean.TRUE.equals(s.eval(EXPIRED_JS))) throw new SessionExpired();
            Thread.sleep(3000);
        }
        if (code == null) throw new IOException("Không nhận được mã OTP sau 150s (xem hộp thư " + inbox + ")");
        // 4) nhập mã + nhớ thiết bị + Next (tab đăng nhập lên trước: có thể vừa mở tab đọc hộp thư)
        try {
            s.send("Page.bringToFront", Map.of());
        } catch (Exception ignored) {
            // không quan trọng
        }
        s.eval("(" + codeSel + ").focus()");
        type(s, code);
        Thread.sleep(400);
        s.eval("document.querySelector('input[type=checkbox]') && document.querySelector('input[type=checkbox]').click()");
        clickByText(s, "next");
        long okEnd = System.currentTimeMillis() + 45_000L;
        while (System.currentTimeMillis() < okEnd) {
            if (Boolean.TRUE.equals(s.eval("!!document.querySelector('textarea')"))) return true;
            if (Boolean.TRUE.equals(s.eval(EXPIRED_JS))) throw new SessionExpired();
            Thread.sleep(1000);
        }
        return false;
    }

    /** Gõ chữ bằng phím thật (khung đăng nhập nhận value qua sự kiện bàn phím). */
    private static void type(ChromeCdp.Session s, String text) throws Exception {
        s.send("Input.insertText", Map.of("text", text));
    }

    /** Bấm nút / link có nội dung đúng {@code text} (không phân biệt hoa thường). */
    private static void clickByText(ChromeCdp.Session s, String text) throws Exception {
        s.eval("[...document.querySelectorAll('button,a')].find(b => b.textContent.trim().toLowerCase() === " + Json.write(text)
                + " && b.offsetParent)?.click()");
    }

    private static boolean waitEval(ChromeCdp.Session s, String js, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (Boolean.TRUE.equals(s.eval("!!(" + js + ")"))) return true;
            Thread.sleep(800);
        }
        return false;
    }

    /** Từ link hộp thư tạm (vd https://tuan89.site/?email=…) suy ra API đọc hộp thư cho {@code email}. */
    static String inboxApi(String otpUrl, String email) {
        if (otpUrl == null || otpUrl.isBlank()) return null;
        try {
            java.net.URI u = java.net.URI.create(otpUrl.trim());
            String origin = u.getScheme() + "://" + u.getAuthority();
            return origin + "/api/temp-mail/inbox?email=" + java.net.URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Đọc hộp thư tạm. Thử trực tiếp từ app trước; không được (21/12/2026: DNS của máy – VPN bật toàn máy – không phân giải được
     * tuan89.site, DNS công cộng thì được) thì đọc qua chính Chrome của tài khoản (mở tab tới API, lấy chữ trên trang): Chrome
     * đi qua Urban VPN / proxy riêng nên phân giải tên miền ở phía máy chủ VPN.
     */
    private Object fetchInbox(String acct, String inbox) throws Exception {
        try {
            java.net.http.HttpResponse<String> r = HTTP.send(
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create(inbox)).timeout(java.time.Duration.ofSeconds(20))
                            .header("User-Agent", "Mozilla/5.0").GET().build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            return Json.parse(r.body());
        } catch (Exception direct) {
            try {
                return Json.parse(getViaPublicDns(inbox));
            } catch (Exception doh) {
                log.debug("Đọc hộp thư qua DNS công cộng lỗi: {}", doh.toString());
            }
            if (acct == null) throw direct;
            String tab = openTab(acct, inbox);
            try (ChromeCdp.Session s = page(acct, tab)) {
                for (int i = 0; i < 20; i++) {
                    Object t = s.eval("document.readyState === 'complete' && document.body ? document.body.innerText : null");
                    if (t instanceof String str && str.indexOf('{') >= 0 && str.lastIndexOf('}') > str.indexOf('{')) {
                        return Json.parse(str.substring(str.indexOf('{'), str.lastIndexOf('}') + 1));
                    }
                    Thread.sleep(500);
                }
                throw new IOException("Không đọc được hộp thư qua Chrome (" + direct.getClass().getSimpleName() + ")");
            } finally {
                closeTarget(acct, tab);
            }
        }
    }

    /**
     * GET https khi DNS của máy không phân giải được tên miền: hỏi IP qua DNS-over-HTTPS của Cloudflare (1.1.1.1, gọi bằng IP
     * nên không cần DNS), nối thẳng tới IP đó nhưng vẫn bắt tay TLS + kiểm chứng chỉ theo đúng tên miền.
     */
    static String getViaPublicDns(String url) throws Exception {
        java.net.URI u = java.net.URI.create(url);
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : 443;
        java.net.http.HttpResponse<String> dns = HTTP.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                        "https://1.1.1.1/dns-query?type=A&name=" + java.net.URLEncoder.encode(host, java.nio.charset.StandardCharsets.UTF_8)))
                .timeout(java.time.Duration.ofSeconds(10)).header("accept", "application/dns-json").GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        String ip = null;
        for (Object a : Json.list(Json.parse(dns.body()), "Answer")) {
            String d = Json.str(a, "data");
            if (d != null && d.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
                ip = d;
                break;
            }
        }
        if (ip == null) throw new IOException("DNS công cộng không có IP cho " + host);
        java.net.Socket raw = new java.net.Socket();
        raw.connect(new java.net.InetSocketAddress(ip, port), 15_000);
        raw.setSoTimeout(20_000);
        javax.net.ssl.SSLSocket tls = (javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault())
                .createSocket(raw, host, port, true);
        javax.net.ssl.SSLParameters sp = tls.getSSLParameters();
        sp.setEndpointIdentificationAlgorithm("HTTPS"); // kiểm chứng chỉ theo tên miền
        sp.setServerNames(List.of(new javax.net.ssl.SNIHostName(host)));
        tls.setSSLParameters(sp);
        try (tls) {
            tls.startHandshake();
            String path = u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
            String req = "GET " + path + " HTTP/1.1" + CRLF + "Host: " + host + CRLF + "User-Agent: Mozilla/5.0" + CRLF
                    + "Accept: application/json" + CRLF + "Accept-Encoding: identity" + CRLF + "Connection: close" + CRLF + CRLF;
            tls.getOutputStream().write(req.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
            tls.getOutputStream().flush();
            return httpBody(tls.getInputStream().readAllBytes());
        }
    }

    private static final String CRLF = "\r\n";

    /** Thân của một trả lời HTTP/1.1 thô (gỡ chunked nếu có), đọc theo byte rồi mới giải mã UTF-8. */
    static String httpBody(byte[] all) throws IOException {
        int sep = -1;
        for (int i = 0; i + 3 < all.length; i++) {
            if (all[i] == '\r' && all[i + 1] == '\n' && all[i + 2] == '\r' && all[i + 3] == '\n') {
                sep = i;
                break;
            }
        }
        if (sep < 0) throw new IOException("Hộp thư trả lời không đúng HTTP");
        String head = new String(all, 0, sep, java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT);
        int pos = sep + 4;
        if (!head.contains("transfer-encoding: chunked")) return new String(all, pos, all.length - pos, java.nio.charset.StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        while (pos < all.length) {
            int eol = pos;
            while (eol + 1 < all.length && !(all[eol] == '\r' && all[eol + 1] == '\n')) eol++;
            if (eol + 1 >= all.length) break;
            String sz = new String(all, pos, eol - pos, java.nio.charset.StandardCharsets.ISO_8859_1).trim();
            int semi = sz.indexOf(';');
            if (semi >= 0) sz = sz.substring(0, semi);
            int n;
            try {
                n = Integer.parseInt(sz, 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (n == 0) break;
            int start = eol + 2;
            int take = Math.min(n, all.length - start);
            out.write(all, start, take);
            pos = start + take + 2;
        }
        return out.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Id các mail hiện có (để bỏ qua mã cũ). */
    private java.util.Set<String> inboxIds(String acct, String inbox) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        try {
            for (Object m : Json.list(fetchInbox(acct, inbox), "messages")) {
                String id = Json.str(m, "id");
                if (id != null) ids.add(id);
            }
        } catch (Exception ignored) {
            // hộp thư chưa đọc được, coi như rỗng
        }
        return ids;
    }

    /** Mã OTP của mail MỚI (không nằm trong {@code before}); null nếu chưa có. */
    private String newOtp(String acct, String inbox, java.util.Set<String> before) {
        try {
            for (Object m : Json.list(fetchInbox(acct, inbox), "messages")) {
                String id = Json.str(m, "id");
                String code = Json.str(m, "otp_code");
                if (code != null && !code.isBlank() && (id == null || !before.contains(id))) return code.trim();
            }
        } catch (Exception ignored) {
            // thử lại vòng sau
        }
        return null;
    }

    /** Tải lại các tab muse.ai khác của hồ sơ (trừ tab {@code except}) để chúng nhận cookie vừa chèn. */
    private void reloadMuseTabs(String acct, String except) {
        try {
            for (Map<String, Object> p : browser(acct).pages()) {
                if (except != null && except.equals(p.get("id"))) continue;
                if (!String.valueOf(p.get("url")).startsWith(HOME)) continue;
                try (ChromeCdp.Session s = ChromeCdp.Session.connect(String.valueOf(p.get("ws")))) {
                    s.send("Page.navigate", Map.of("url", HOME), 15);
                } catch (Exception ignored) {
                    // tab đang bận
                }
            }
        } catch (Exception e) {
            log.debug("reloadMuseTabs: {}", e.toString());
        }
    }

    /** Tách chuỗi cookie dán vào thành các cookie đặt cho muse.ai (giữ nguyên value đã URL-encode). */
    static List<Map<String, Object>> parseCookies(String cookieStr) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (cookieStr == null) return out;
        String s = cookieStr.trim();
        // bỏ tiền tố "Cookie:" nếu có, rồi tách theo ';'
        s = s.replaceFirst("(?i)^cookie:\\s*", "");
        for (String part : s.split(";")) {
            String p = part.trim();
            int eq = p.indexOf('=');
            if (eq <= 0) continue;
            String name = p.substring(0, eq).trim();
            String value = p.substring(eq + 1).trim();
            if (name.isEmpty() || value.isEmpty()) continue;
            Map<String, Object> ck = new LinkedHashMap<>();
            ck.put("url", HOME);
            ck.put("name", name);
            ck.put("value", value);
            ck.put("domain", ".muse.ai");
            ck.put("path", "/");
            ck.put("secure", true);
            ck.put("httpOnly", true);
            ck.put("sameSite", "Lax");
            ck.put("expires", System.currentTimeMillis() / 1000.0 + 180L * 24 * 3600);
            out.add(ck);
        }
        return out;
    }

    /** Đã đăng nhập chưa (null = Chrome của tài khoản chưa mở). */
    public Boolean loggedIn(String acct) throws Exception {
        if (!running(acct)) return null;
        ChromeCdp c = browser(acct);
        for (Map<String, Object> p : c.pages()) { // tab muse.ai đang mở có ô nhắn tin = đã đăng nhập
            if (!String.valueOf(p.get("url")).startsWith(HOME)) continue;
            try (ChromeCdp.Session s = ChromeCdp.Session.connect(String.valueOf(p.get("ws")))) {
                if (Boolean.TRUE.equals(s.eval("!!document.querySelector('textarea')"))) return true;
            } catch (Exception ignored) {
                // tab đang bận, thử cách dưới
            }
        }
        String target = null;
        try {
            target = openTab(acct, HOME);
            try (ChromeCdp.Session s = page(acct, target)) {
                return waitComposer(s, 45_000) != null;
            }
        } finally {
            closeTarget(acct, target);
        }
    }

    /** Trạng thái chung + từng tài khoản (check=true: kiểm tra đăng nhập từng tài khoản đang mở Chrome – chậm). */
    public Map<String, Object> status(boolean check) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("proxy", config.museProxy());
        m.put("maxParallel", config.museMaxParallel());
        m.put("limit", config.museVideoLimit());
        m.put("cooldownHours", config.museCooldownHours());
        List<Map<String, Object>> list = new ArrayList<>();
        for (MuseAccounts.Account a : accounts.all()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", a.id);
            x.put("name", a.name);
            x.put("email", a.email);
            x.put("otpUrl", a.otpUrl);
            x.put("hasCookie", a.cookie != null && !a.cookie.isBlank());
            x.put("cookieApplied", a.cookieApplied);
            x.put("hasVpn", hasVpnExtension(a.id));
            x.put("enabled", a.enabled);
            x.put("used", a.used);
            x.put("exhaustedUntil", MuseAccounts.exhausted(a) ? a.exhaustedUntil : null);
            x.put("note", a.note);
            x.put("proxy", a.proxy == null ? null : MuseProxyRelay.parse(a.proxy) != null ? MuseProxyRelay.parse(a.proxy).display() : a.proxy);
            x.put("ip", a.ip);
            x.put("ipWhere", a.ipCountry);
            x.put("ipAt", a.ipAt > 0 ? a.ipAt : null);
            boolean shared = false;
            if (a.ip != null) for (MuseAccounts.Account o : accounts.all())
                if (o != a && a.ip.equals(o.ip) && Math.abs(a.ipAt - o.ipAt) < 6 * 3_600_000L) shared = true;
            x.put("ipShared", shared);
            synchronized (inFlight) {
                x.put("running", inFlight.getOrDefault(a.id, 0));
            }
            boolean open = running(a.id);
            x.put("chromeOpen", open);
            if (check && open) {
                try {
                    x.put("loggedIn", loggedIn(a.id));
                } catch (Exception e) {
                    x.put("loggedIn", null);
                }
            }
            list.add(x);
        }
        m.put("accounts", list);
        return m;
    }

    public void closeBrowser(String acct) {
        synchronized (chromes) {
            ChromeCdp c = chromes.remove(acct);
            if (c == null) c = ChromeCdp.attach(MuseAccounts.profileDir(acct));
            if (c != null) c.close();
        }
    }

    public void closeAll() {
        for (MuseAccounts.Account a : accounts.all()) closeBrowser(a.id);
    }

    // ---------- chọn tài khoản ----------

    /** Hết lượt ở mọi tài khoản Muse (dự án nên tạm dừng). */
    public static final class Exhausted extends IllegalStateException {
        Exhausted(String msg) {
            super(msg);
        }
    }

    /**
     * Chọn tài khoản còn lượt và còn chỗ chạy, giữ chỗ (inFlight+1). Chờ khi các tài khoản còn lượt đều đang bận;
     * ném {@link Exhausted} khi không tài khoản nào còn lượt.
     */
    private String acquire(java.util.Set<String> skip, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        int limit = config.museVideoLimit();
        int per = config.museMaxParallel();
        while (true) {
            String best = null;
            int bestLeft = -1;
            boolean anyLeft = false;
            synchronized (inFlight) {
                for (MuseAccounts.Account a : accounts.all()) {
                    if (!a.enabled || MuseAccounts.exhausted(a) || skip.contains(a.id)) continue;
                    // tài khoản nhập hàng loạt (cookie / email+OTP) mà chưa đăng nhập xong thì chưa chia clip
                    boolean hasCreds = (a.cookie != null && !a.cookie.isBlank()) || (a.email != null && a.otpUrl != null && !a.otpUrl.isBlank());
                    if (hasCreds && !a.cookieApplied) continue;
                    int busy = inFlight.getOrDefault(a.id, 0);
                    int left = (limit > 0 ? limit - a.used : 1000) - busy; // giữ chỗ cho clip đang chạy
                    if (left <= 0) continue;
                    anyLeft = true;
                    if (busy >= per) continue;
                    if (left > bestLeft) {
                        best = a.id;
                        bestLeft = left;
                    }
                }
                if (best != null) {
                    inFlight.merge(best, 1, Integer::sum);
                    return best;
                }
            }
            if (!anyLeft) {
                boolean someBusy;
                synchronized (inFlight) {
                    someBusy = inFlight.values().stream().anyMatch(n -> n > 0);
                }
                if (!someBusy) throw new Exhausted(exhaustedMessage(limit));
            }
            say.accept(anyLeft ? "Chờ tài khoản Muse rảnh (mỗi tài khoản tối đa " + per + " clip cùng lúc)…"
                    : "Các tài khoản Muse còn lượt đang bận, chờ…");
            sleepUnlessCancelled(5000, cancelled);
        }
    }

    private void release(String acct) {
        synchronized (inFlight) {
            inFlight.merge(acct, -1, Integer::sum);
            if (inFlight.get(acct) <= 0) inFlight.remove(acct);
        }
    }

    private String exhaustedMessage(int limit) {
        StringBuilder b = new StringBuilder("Hết lượt Muse ở mọi tài khoản");
        long soonest = Long.MAX_VALUE;
        int on = 0;
        for (MuseAccounts.Account a : accounts.all()) {
            if (!a.enabled) continue;
            on++;
            if (MuseAccounts.exhausted(a)) soonest = Math.min(soonest, a.exhaustedUntil);
        }
        b.append(" (").append(on).append(" tài khoản, mỗi tài khoản ").append(limit).append(" video)");
        if (soonest != Long.MAX_VALUE) {
            b.append(" – sớm nhất có lượt lại lúc ").append(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM")
                    .format(java.time.Instant.ofEpochMilli(soonest).atZone(java.time.ZoneId.systemDefault())));
        }
        return b.append(". Thêm tài khoản ở Cài đặt › Muse (hoặc bấm \"Đặt lại\" nếu Muse đã cho lượt mới) rồi bấm Chạy").toString();
    }

    // ---------- tạo video ----------

    /** Kết quả một clip Muse: tài khoản, đường dẫn đoạn chat và thông tin video. */
    public record Result(String account, String threadUrl, double seconds, int width, int height) {}

    /** Mã theo dõi lưu vào clip: "tàikhoản|url đoạn chat" (bản cũ chỉ có url → tài khoản 1). */
    public static String token(String acct, String url) {
        return acct + "|" + url;
    }

    /**
     * Gửi một clip lên Muse và chờ video về {@code target}.
     *
     * @param resume null = gửi mới; khác null = mã {@link #token} của đoạn chat đã gửi (app khởi động lại) → theo dõi tiếp
     * @param onSent nhận mã {@link #token} ngay khi gửi xong (lưu vào clip để theo dõi tiếp)
     */
    public Result generate(String prompt, List<Path> images, int seconds, String ratio, String resume, Path target,
                           Consumer<String> say, Consumer<String> onSent, BooleanSupplier cancelled) throws Exception {
        String acct = null;
        String threadUrl = null;
        if (resume != null && !resume.isBlank()) {
            int bar = resume.indexOf('|');
            acct = bar > 0 ? resume.substring(0, bar) : "1";
            threadUrl = bar > 0 ? resume.substring(bar + 1) : resume;
            synchronized (inFlight) {
                inFlight.merge(acct, 1, Integer::sum);
            }
        }
        java.util.Set<String> skip = new java.util.HashSet<>();
        List<Path> small = null;
        int regionTries = 0;
        while (true) {
            if (acct == null) {
                acct = acquire(skip, say, cancelled);
                threadUrl = null;
            }
            MuseAccounts.Account info = accounts.get(acct);
            String label = info == null ? "Muse " + acct : info.name;
            String tab = null;
            try {
                tab = openTab(acct, threadUrl != null ? threadUrl : NEW_THREAD);
                try (ChromeCdp.Session s = page(acct, tab)) {
                    keepActive(s);
                    if (waitComposer(s, 60_000) == null) {
                        accounts.setNote(acct, "Chưa đăng nhập");
                        throw new NotLoggedIn(label);
                    }
                    if (threadUrl == null) {
                        requireCountry(acct, s, label, say, cancelled);
                        if (small == null) small = images.isEmpty() ? List.of() : shrink(images, say);
                        if (!small.isEmpty()) attach(s, small, say);
                        say.accept("Đang gửi prompt lên " + label + (regionTries > 0 ? " (lần " + (regionTries + 1) + ")" : "") + "…");
                        send(s, wrap(prompt, images.size(), seconds, ratio));
                        waitDelivered(s, say);
                        threadUrl = String.valueOf(s.eval("location.href"));
                        onSent.accept(token(acct, threadUrl));
                    } else {
                        say.accept("Theo dõi tiếp đoạn chat " + label + ": " + threadUrl);
                    }
                    Result r = waitAndDownload(acct, tab, s, seconds, target, say, cancelled, threadUrl);
                    accounts.countVideo(acct, config.museVideoLimit(), config.museCooldownMs());
                    if (info != null && "Chưa đăng nhập".equals(info.note)) accounts.setNote(acct, null);
                    release(acct);
                    return r;
                }
            } catch (QuotaReached e) {
                accounts.markExhausted(acct, config.museCooldownMs(), "Hết lượt: Muse báo hết lượt tạo video của tuần");
                say.accept(label + " hết lượt tạo video của tuần – nghỉ tài khoản này, chuyển sang tài khoản khác…");
                skip.add(acct);
                release(acct);
                acct = null;
            } catch (NotLoggedIn e) {
                say.accept(e.getMessage() + " – thử tài khoản khác…");
                skip.add(acct);
                release(acct);
                acct = null;
            } catch (RegionBlocked e) {
                // Muse chặn theo khu vực (IP VPN lúc đó không được nhận là Mỹ): gửi lại ở đoạn chat mới sau 1 phút
                if (++regionTries >= REGION_RETRIES) {
                    release(acct);
                    throw new IOException("Muse chặn tạo video theo khu vực " + regionTries + " lần liền (IP VPN không được nhận là Mỹ) – đổi server Urban VPN "
                            + "(chọn United States khác) trong Chrome của " + label + " rồi chạy lại clip. Đoạn chat cuối: " + threadUrl);
                }
                say.accept(label + ": Muse báo không khả dụng ở khu vực này (lần " + regionTries + ") – 60s sau gửi lại ở đoạn chat mới…");
                threadUrl = null;
                sleepUnlessCancelled(60_000, cancelled);
            } catch (Exception e) {
                release(acct);
                throw e;
            } finally {
                closeTarget(acct, tab);
            }
        }
    }

    /** Tài khoản chưa đăng nhập (không thấy ô nhắn tin). */
    static final class NotLoggedIn extends IOException {
        NotLoggedIn(String label) {
            super(label + " chưa đăng nhập Muse – vào Cài đặt › Muse bấm \"Mở Chrome\" của tài khoản này và đăng nhập (bật VPN Mỹ)");
        }
    }

    /** Muse báo tài khoản hết lượt tạo video. */
    static final class QuotaReached extends IOException {
        QuotaReached() {
            super("Muse: tài khoản hết lượt tạo video");
        }
    }

    /** Muse báo hết lượt / đạt giới hạn tạo video (đọc trong khung đoạn chat). */
    // Câu thật của Muse (19/12/2026): "You've reached your weekly video generation limit. Upgrade now to create more videos."
    static final String QUOTA_RE = "/(reached|hit|used up|exceeded|run out of)[^.]{0,50}(limit|quota|allowance|generations|videos)"
            + "|upgrade (now )?to create more videos"
            + "|(video|generation|daily) (limit|quota)[^.]{0,30}(reached|hit|exceeded|used)|no (more )?(video )?generations left"
            + "|hết lượt|đạt (tới )?giới hạn|vượt (quá )?giới hạn|hết hạn mức|hết số lượt|giới hạn (tạo|số) video/i";
    /** Hết lượt là của cả tài khoản và có thể hiện thành banner ngoài khung chat → đọc cả trang. */
    private static final String QUOTA_JS = "(() => { const t = document.body.innerText;"
            + " return " + QUOTA_RE + ".test(t) })()";

    /** Số lần gửi lại khi Muse chặn theo khu vực. */
    private static final int REGION_RETRIES = 3;

    /** Muse trả lời "tạo video không khả dụng cho tài khoản ở khu vực của bạn". */
    static final class RegionBlocked extends IOException {
        RegionBlocked() {
            super("Muse: tạo video không khả dụng ở khu vực này");
        }
    }

    static final String REGION_BLOCKED_RE = "/(not|isn.t|is not|unavailable)[^.]{0,60}(your|this) (region|country|area|location)"
            + "|không khả dụng[^.]{0,60}khu vực|khu vực của bạn[^.]{0,40}(chặn|không)/i";
    /** Chỉ đọc khung đoạn chat (role=log), không đọc danh sách việc bên phải (có tóm tắt của các clip khác). */
    private static final String REGION_BLOCKED_JS = "(() => { const t = (document.querySelector('[role=log]') || document.body).innerText.slice(-2500);"
            + " return " + REGION_BLOCKED_RE + ".test(t) })()";

    /** Ghi IP hiện tại của hồ sơ (sau khi bấm "Bật US") để bảng tài khoản hiện IP và báo trùng. */
    private void noteIp(String acct, ChromeCdp.Session s) {
        MuseAccounts.Account a = accounts.get(acct);
        exitCountry(acct, s, null, a != null && a.name != null ? a.name : acct);
    }

    /** Quốc gia của IP mà Chrome Muse đang đi ra (qua extension VPN); null nếu không đọc được. Ghi luôn IP vào tài khoản. */
    private String exitCountry(String acct, ChromeCdp.Session s, Consumer<String> say, String label) {
        try {
            Object c = s.evalStrict("fetch('https://ipinfo.io/json', {cache: 'no-store'}).then(r => r.json())"
                    + ".then(j => (j.country || '') + '|' + (j.ip || '') + '|' + (j.city || '')).catch(() => null)", 20);
            if (!(c instanceof String str) || str.isBlank()) return null;
            String[] p = str.split("\\|", -1);
            String country = p[0].isBlank() ? null : p[0];
            String ip = p.length > 1 && !p[1].isBlank() ? p[1] : null;
            if (ip != null && country != null) {
                String where = p.length > 2 && !p[2].isBlank() ? country + " · " + p[2] : country;
                List<String> same = accounts.setIp(acct, ip, where);
                if (!same.isEmpty() && say != null) {
                    say.accept("⚠ " + label + " đang ra cùng IP " + ip + " với " + String.join(", ", same)
                            + " – Urban VPN cấp trùng máy chủ; nên bấm nối lại VPN ở một hồ sơ để đổi IP");
                }
                log.info("Muse {}: IP {} ({}){}", label, ip, where, same.isEmpty() ? "" : " – TRÙNG với " + same);
            }
            return country;
        } catch (Exception e) {
            return null;
        }
    }

    /** Trước khi gửi: Chrome Muse phải ra IP đúng nước (mặc định US). Sai nước thì tự bật Urban VPN; không được thì chờ người dùng. */
    private void requireCountry(String acct, ChromeCdp.Session s, String label, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        String want = config.museCountry();
        if (want.isEmpty()) return;
        boolean tried = false;
        long end = System.currentTimeMillis() + 5 * 60_000L;
        while (true) {
            String c = exitCountry(acct, s, say, label);
            if (c == null || want.equalsIgnoreCase(c)) return; // không đọc được IP thì cứ gửi (Muse sẽ tự báo nếu bị chặn)
            if (!tried && hasVpnExtension(acct) && !hasProxy(acct)) { // tự bật VPN một lần (tài khoản dùng proxy riêng thì không)
                tried = true;
                say.accept("Đang tự bật Urban VPN (US) cho " + label + "…");
                try {
                    if (connectVpn(acct)) continue;
                } catch (Exception e) {
                    log.debug("connectVpn {}: {}", acct, e.toString());
                }
            }
            if (System.currentTimeMillis() > end) {
                throw new IOException("Chrome của " + label + " đang ra IP " + c + " (cần " + want + ") – bật Urban VPN chọn United States rồi chạy lại");
            }
            say.accept("⚠ Chrome của " + label + " đang ra IP " + c + ", cần " + want + " – bật Urban VPN (United States); app chờ…");
            sleepUnlessCancelled(15_000, cancelled);
        }
    }

    private static void sleepUnlessCancelled(long ms, BooleanSupplier cancelled) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (cancelled.getAsBoolean()) throw new InterruptedException("Đã dừng");
            Thread.sleep(1000);
        }
    }

    /** Câu dẫn để Muse làm đúng một video theo brief, không hỏi lại, không làm bản nháp. */
    static String wrap(String prompt, int images, int seconds, String ratio) {
        StringBuilder b = new StringBuilder();
        b.append("Make exactly ONE video from the brief below, right now. Do not ask questions and do not make a simpler or draft version first. ");
        b.append("Length: ").append(seconds).append(" seconds. Aspect ratio: ").append(ratio == null ? "16:9" : ratio).append(". ");
        if (images > 0) {
            b.append("The ").append(images).append(" attached images are @Image 1 to @Image ").append(images)
                    .append(", in the order they were attached; use them exactly as the brief says. ");
        }
        b.append("Follow the brief exactly (shots, timing, dialogue, sound).\n\nBRIEF:\n").append(prompt);
        return b.toString();
    }

    // ---------- các bước trên trang ----------

    private ChromeCdp.Session page(String acct, String targetId) throws Exception {
        for (int i = 0; i < 50; i++) {
            for (Map<String, Object> p : browser(acct).pages()) {
                if (targetId.equals(p.get("id"))) return ChromeCdp.Session.connect(String.valueOf(p.get("ws")));
            }
            Thread.sleep(200);
        }
        throw new IOException("Không kết nối được tab Muse");
    }

    private void closeTarget(String acct, String targetId) {
        if (targetId == null || acct == null) return;
        try (ChromeCdp.Session b = browser(acct).browser()) {
            b.send("Target.closeTarget", Map.of("targetId", targetId));
        } catch (Exception e) {
            log.debug("Không đóng được tab Muse: {}", e.toString());
        }
    }

    /**
     * Mở tab hiển thị rồi điều hướng tới {@code url}. Tab nền bị Chrome giảm tốc / không dựng trang (Muse báo "Delivery not
     * confirmed", ô nhắn tin không hiện); tạo tab thẳng với url đôi khi kẹt ở about:blank nên điều hướng bằng Page.navigate.
     */
    private String openTab(String acct, String url) throws Exception {
        String tab;
        try (ChromeCdp.Session b = browser(acct).browser()) {
            tab = Json.str(b.send("Target.createTarget", Map.of("url", "about:blank")), "targetId");
        }
        if (tab == null) throw new IOException("Không mở được tab Muse");
        try (ChromeCdp.Session s = page(acct, tab)) {
            keepActive(s);
            s.send("Page.navigate", Map.of("url", url), 30);
        }
        return tab;
    }

    /** Cạnh dài tối đa của ảnh gửi Muse (ảnh gốc 5–10 MB qua VPN tải rất chậm → "Still sending"). */
    private static final int MAX_SIDE = 1600;

    /** Thu nhỏ ảnh tham chiếu về JPEG cạnh dài ≤1600px vào thư mục tạm (giữ thứ tự, tên theo mã ảnh). */
    static List<Path> shrink(List<Path> images, Consumer<String> say) throws IOException {
        Path dir = Files.createTempDirectory("muse-refs-");
        List<Path> out = new ArrayList<>();
        long before = 0, after = 0;
        for (Path p : images) {
            before += Files.size(p);
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(p.toFile());
            if (src == null) throw new IOException("Không đọc được ảnh " + p.getFileName());
            double k = Math.min(1.0, (double) MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
            int w = (int) Math.round(src.getWidth() * k), h = (int) Math.round(src.getHeight() * k);
            java.awt.image.BufferedImage dst = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = dst.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(src, 0, 0, w, h, null);
            g.dispose();
            String base = p.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            Path f = dir.resolve(String.format("%02d-%s.jpg", out.size() + 1, base));
            javax.imageio.ImageWriter wr = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
            javax.imageio.ImageWriteParam prm = wr.getDefaultWriteParam();
            prm.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            prm.setCompressionQuality(0.88f);
            try (javax.imageio.stream.ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(f.toFile())) {
                wr.setOutput(ios);
                wr.write(null, new javax.imageio.IIOImage(dst, null, null), prm);
            } finally {
                wr.dispose();
            }
            after += Files.size(f);
            out.add(f);
        }
        say.accept("Đã thu nhỏ " + out.size() + " ảnh: " + before / 1_048_576 + " MB → " + Math.max(1, after / 1_048_576) + " MB");
        return out;
    }

    /** Chờ tin nhắn (kèm ảnh) tới máy chủ Muse: hết dòng "Still sending / Đang gửi" (VPN chậm có thể mất vài phút). */
    private static void waitDelivered(ChromeCdp.Session s, Consumer<String> say) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 10 * 60_000L) {
            Thread.sleep(3000);
            Object sending = s.eval("/still sending|sending…|đang gửi/i.test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))");
            if (!Boolean.TRUE.equals(sending)) return;
            if (Boolean.TRUE.equals(s.eval(UNDELIVERED))) break;
            say.accept("Muse đang nhận tin nhắn + ảnh (" + (System.currentTimeMillis() - start) / 1000 + "s)…");
        }
        throw new IOException("Muse chưa nhận được tin nhắn (vẫn \"Still sending\" / Delivery not confirmed) – VPN / mạng của Chrome Muse quá chậm, thử server VPN khác rồi chạy lại");
    }

    /** Báo trang luôn được xem / đang focus để Chrome không giảm tốc hay đóng băng tab Muse khi cửa sổ bị che. */
    private static void keepActive(ChromeCdp.Session s) {
        try {
            s.send("Emulation.setFocusEmulationEnabled", Map.of("enabled", true));
            s.send("Page.enable", Map.of());
            s.send("Page.setWebLifecycleState", Map.of("state", "active"));
        } catch (Exception e) {
            log.debug("keepActive: {}", e.toString());
        }
    }

    /** Muse báo tin nhắn chưa tới máy chủ ("Delivery not confirmed" / "chưa gửi được"). */
    private static final String UNDELIVERED = "/delivery not confirmed|not delivered|couldn.t send|failed to send|chưa gửi được|không gửi được|gửi không thành công/i"
            + ".test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))";

    /** JS tìm ô nhắn tin (textarea đang hiện, không nằm trong hộp thoại). */
    private static final String COMPOSER = "[...document.querySelectorAll('textarea')].find(t => t.offsetParent && !t.closest('[role=dialog]'))";

    /** Chờ ô nhắn tin hiện ra; null nếu hết giờ (thường là chưa đăng nhập). */
    private static Object waitComposer(ChromeCdp.Session s, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Object ok = s.eval("!!(" + COMPOSER + ")");
            if (Boolean.TRUE.equals(ok)) return Boolean.TRUE;
            Thread.sleep(1000);
        }
        return null;
    }

    /** Gắn ảnh vào ô file của khung chat (CDP DOM.setFileInputFiles – không giới hạn dung lượng như kéo thả). */
    private static void attach(ChromeCdp.Session s, List<Path> images, Consumer<String> say) throws Exception {
        say.accept("Đang gắn " + images.size() + " ảnh tham chiếu vào Muse…");
        Object doc = s.send("DOM.getDocument", Map.of("depth", 0));
        Object root = Json.path(doc, "root", "nodeId");
        Object q = s.send("DOM.querySelector", Map.of("nodeId", root, "selector", "input[type=file]"));
        Object node = Json.path(q, "nodeId");
        if (!(node instanceof Number n) || n.intValue() == 0) throw new IOException("Không thấy ô đính kèm ảnh trên Muse (giao diện đã đổi?)");
        List<String> files = new ArrayList<>();
        for (Path p : images) files.add(p.toAbsolutePath().toString());
        s.send("DOM.setFileInputFiles", Map.of("nodeId", node, "files", files), 30);
        // chờ Muse tải ảnh lên (mỗi ảnh vài giây)
        Thread.sleep(3000L + 1500L * images.size());
    }

    /** Dán chữ vào ô nhắn tin rồi Enter; ô chưa trống thì bấm nút gửi. */
    private static void send(ChromeCdp.Session s, String text) throws Exception {
        s.eval("(" + COMPOSER + ")?.focus()");
        s.send("Input.insertText", Map.of("text", text), 30);
        Thread.sleep(800);
        key(s, "Enter", 13);
        for (int i = 0; i < 10; i++) {
            Thread.sleep(1000);
            Object left = s.eval("((" + COMPOSER + ")?.value || '').length");
            if (left instanceof Number n && n.intValue() == 0) return;
            if (i == 4) {
                s.eval("[...document.querySelectorAll('button')].find(b => /gửi|send/i.test(b.getAttribute('aria-label') || '') && !b.disabled)?.click()");
            }
        }
        throw new IOException("Muse chưa nhận tin nhắn (ô nhắn tin vẫn còn chữ) – có thể ảnh chưa tải xong hoặc prompt quá dài");
    }

    private static void key(ChromeCdp.Session s, String key, int code) throws Exception {
        Map<String, Object> down = new LinkedHashMap<>();
        down.put("type", "keyDown");
        down.put("key", key);
        down.put("code", key);
        down.put("windowsVirtualKeyCode", code);
        if ("Enter".equals(key)) down.put("text", "\r");
        s.send("Input.dispatchKeyEvent", down);
        Map<String, Object> up = new LinkedHashMap<>(down);
        up.put("type", "keyUp");
        up.remove("text");
        s.send("Input.dispatchKeyEvent", up);
    }

    /** Tên các file .mp4 Muse đã gửi trong đoạn chat (theo nhãn nút video). */
    private static final String VIDEO_NAMES = "[...new Set([...document.querySelectorAll('[aria-label*=\".mp4\"]')]"
            + ".map(b => (b.getAttribute('aria-label').match(/([^\\s\\/]+\\.mp4)/) || [])[1]).filter(Boolean))]";

    private Result waitAndDownload(String acct, String tab, ChromeCdp.Session first, int seconds, Path target, Consumer<String> say,
                                   BooleanSupplier cancelled, String threadUrl) throws Exception {
        ChromeCdp.Session s = first;
        int drops = 0;
        long start = System.currentTimeMillis();
        long firstVideoAt = 0;
        boolean nudged = false;
        Map<String, double[]> seen = new LinkedHashMap<>(); // tên file → [giây, rộng, cao]
        while (true) {
            if (cancelled.getAsBoolean()) throw new InterruptedException("Đã dừng – video Muse (nếu có) vẫn ở đoạn chat " + threadUrl);
            long now = System.currentTimeMillis();
            Object names;
            try {
                names = s.eval(VIDEO_NAMES);
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(REGION_BLOCKED_JS))) throw new RegionBlocked();
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(QUOTA_JS))) throw new QuotaReached();
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(EXPIRED_JS))) throw new IOException(
                        "Muse báo phiên đăng nhập hết hạn khi tạo video – đăng nhập lại tài khoản này (cookie mới hoặc đăng nhập OTP) rồi chạy lại. Đoạn chat: " + threadUrl);
                if (now - start > 60_000 && now - start < 5 * 60_000 && Boolean.TRUE.equals(s.eval(UNDELIVERED))) {
                    throw new IOException("Muse báo tin nhắn chưa gửi tới máy chủ (Delivery not confirmed) – kiểm tra VPN / mạng của Chrome Muse rồi chạy lại clip");
                }
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                // kết nối DevTools tới tab bị ngắt (tab chuyển tiến trình / Chrome bận) → nối lại đúng tab
                if (++drops > 5) throw new IOException("Mất kết nối tới tab Muse – xem đoạn chat " + threadUrl, e);
                say.accept("Mất kết nối tab Muse, nối lại (" + drops + ")…");
                if (s != first) s.close();
                Thread.sleep(3000);
                s = page(acct, tab);
                keepActive(s);
                continue;
            }
            if (names instanceof List<?> list) {
                for (Object o : list) {
                    String name = String.valueOf(o);
                    if (seen.containsKey(name)) continue;
                    double[] info = probe(s, name);
                    if (info == null) continue; // trình xem chưa mở được, thử vòng sau
                    seen.put(name, info);
                    if (firstVideoAt == 0) firstVideoAt = now;
                    say.accept("Muse đã gửi " + name + " (" + Math.round(info[0]) + "s, " + (int) info[1] + "×" + (int) info[2] + ")");
                }
            }
            // Mở lại đoạn chat: Muse hiện video thành trình phát ngay trong trang (không có nút tên .mp4) → lấy theo src
            if (s.eval(INLINE_VIDEOS) instanceof List<?> inl) {
                for (Object o : inl) {
                    if (!(o instanceof List<?> v) || v.size() != 4) continue;
                    String key = "src:" + v.get(0);
                    if (seen.containsKey(key)) continue;
                    double[] info = {((Number) v.get(1)).doubleValue(), ((Number) v.get(2)).doubleValue(), ((Number) v.get(3)).doubleValue()};
                    seen.put(key, info);
                    if (firstVideoAt == 0) firstVideoAt = now;
                    say.accept("Thấy video Muse trong trang (" + Math.round(info[0]) + "s, " + (int) info[1] + "×" + (int) info[2] + ")");
                }
            }
            String best = longest(seen);
            if (best != null) {
                double got = seen.get(best)[0];
                boolean full = got >= seconds - 3;
                if (full || now - firstVideoAt > DRAFT_GRACE_MS || now - start > MAX_WAIT_MS) {
                    say.accept("Đang tải " + best + " từ Muse…");
                    download(s, best, target);
                    double[] i = seen.get(best);
                    return new Result(acct, threadUrl, i[0], (int) i[1], (int) i[2]);
                }
                say.accept("Muse gửi bản ngắn " + Math.round(got) + "s, chờ bản " + seconds + "s…");
            } else {
                if (now - start > MAX_WAIT_MS) throw new IOException("Muse không trả video sau " + MAX_WAIT_MS / 60_000 + " phút – xem đoạn chat " + threadUrl);
                if (!nudged && now - start > NUDGE_AFTER_MS && !busy(s)) {
                    nudged = true;
                    say.accept("Muse chưa làm video – nhắc làm luôn…");
                    send(s, "Please make the video now exactly as the brief says, no questions.");
                } else {
                    say.accept("Muse đang làm video (" + (now - start) / 1000 + "s)…");
                }
            }
            Thread.sleep(10_000);
        }
    }

    /** Muse còn đang làm (có dòng trạng thái "Tạo video" / "đang"…) – chỉ để quyết định có nhắc hay không. */
    private static boolean busy(ChromeCdp.Session s) throws Exception {
        Object r = s.eval("/tạo video|tạo nhạc|đang làm|generating|creating/i.test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))");
        return Boolean.TRUE.equals(r);
    }

    private static String longest(Map<String, double[]> seen) {
        String best = null;
        for (var e : seen.entrySet()) if (best == null || e.getValue()[0] > seen.get(best)[0]) best = e.getKey();
        return best;
    }

    /** JS mở trình xem video theo tên file. */
    private static String openViewer(String name) {
        // nút đang hiện trước; không có thì nút nào cũng được (cuộn tới rồi bấm)
        return "(() => { const all = [...document.querySelectorAll('[aria-label*=' + JSON.stringify(" + Json.write(name) + ") + ']')];"
                + " const b = all.find(x => x.offsetParent) || all[0]; if (!b) return false; b.scrollIntoView({block: 'center'}); b.click();"
                + " return true; })()";
    }

    /** Mở trình xem video, thử lại vài lần (ngay sau khi đóng trình xem, nút video có thể chưa bấm được). */
    private static boolean openViewerRetry(ChromeCdp.Session s, String name) throws Exception {
        for (int i = 0; i < 10; i++) {
            Object big = s.eval("(() => { const v = " + BIG_VIDEO + "; return !!(v && v.videoWidth >= 640) })()");
            if (Boolean.TRUE.equals(big)) return true; // trình xem đang mở sẵn
            if (Boolean.TRUE.equals(s.eval(openViewer(name)))) return true;
            Thread.sleep(1000);
        }
        return false;
    }

    /** JS: các video ≥640px đã tải xong trên trang: [src, giây, rộng, cao]. */
    private static final String INLINE_VIDEOS = "[...document.querySelectorAll('video')].filter(v => v.videoWidth >= 640 && isFinite(v.duration)"
            + " && v.duration > 0 && (v.currentSrc || v.src)).map(v => [v.currentSrc || v.src, v.duration, v.videoWidth, v.videoHeight])";

    /** JS tìm video lớn nhất đang có trên trang (trình xem), bỏ ảnh động avatar. */
    private static final String BIG_VIDEO = "[...document.querySelectorAll('video')].filter(v => v.videoWidth > 0 && (v.currentSrc || v.src))"
            + ".sort((a, b) => b.videoWidth * b.videoHeight - a.videoWidth * a.videoHeight || b.duration - a.duration)[0]";

    /** Mở trình xem để đọc thời lượng / kích thước video; null nếu chưa đọc được. */
    private static double[] probe(ChromeCdp.Session s, String name) throws Exception {
        if (!Boolean.TRUE.equals(s.eval(openViewer(name)))) return null;
        try {
            for (int i = 0; i < 20; i++) {
                Thread.sleep(500);
                Object r = s.eval("(() => { const v = " + BIG_VIDEO + "; return v && v.videoWidth >= 640 && isFinite(v.duration)"
                        + " ? [v.duration, v.videoWidth, v.videoHeight] : null })()");
                if (r instanceof List<?> l && l.size() == 3) {
                    return new double[] {((Number) l.get(0)).doubleValue(), ((Number) l.get(1)).doubleValue(), ((Number) l.get(2)).doubleValue()};
                }
            }
            return null;
        } finally {
            key(s, "Escape", 27);
            Thread.sleep(500);
        }
    }

    /** Mở trình xem, đọc blob video theo từng khúc base64 rồi ghi ra file (ghi file tạm rồi đổi tên). */
    private static void download(ChromeCdp.Session s, String name, Path target) throws Exception {
        boolean inline = name.startsWith("src:"); // video phát ngay trong trang: tải thẳng theo src, không mở trình xem
        if (!inline && !openViewerRetry(s, name)) throw new IOException("Không mở được video " + name + " trên Muse");
        try {
            Object size = null;
            for (int i = 0; i < 40 && !(size instanceof Number); i++) {
                Thread.sleep(500);
                String src = inline ? Json.write(name.substring(4)) : "(() => { const v = " + BIG_VIDEO + "; return v && v.videoWidth >= 640 ? (v.currentSrc || v.src) : null })()";
                size = s.evalStrict("(async () => { const src = " + src + "; if (!src) return null;"
                        + " window.__museBlob = await fetch(src).then(r => r.blob()); return window.__museBlob.size })()", 120);
            }
            if (!(size instanceof Number n) || n.longValue() == 0) throw new IOException("Không đọc được file video " + name + " trên Muse");
            long total = n.longValue();
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".part");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                for (long off = 0; off < total; off += CHUNK) {
                    long end = Math.min(total, off + CHUNK);
                    Object b64 = s.evalStrict("new Promise((res, rej) => { const fr = new FileReader(); fr.onload = () => res(fr.result.split(',')[1]);"
                            + " fr.onerror = rej; fr.readAsDataURL(window.__museBlob.slice(" + off + ", " + end + ")) })", 60);
                    if (!(b64 instanceof String str)) throw new IOException("Đọc video Muse bị ngắt ở byte " + off);
                    out.write(Base64.getDecoder().decode(str));
                }
            }
            if (Files.size(tmp) != total) throw new IOException("File video Muse thiếu dữ liệu (" + Files.size(tmp) + "/" + total + " byte)");
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            s.eval("window.__museBlob = null");
        } finally {
            key(s, "Escape", 27);
        }
    }
}
