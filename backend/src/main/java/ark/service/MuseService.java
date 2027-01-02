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
import ark.service.muse.MuseProfiles;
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
    static final long MAX_WAIT_MS = 30 * 60_000L;
    /** Đã có video nhưng ngắn hơn yêu cầu (bản nháp) → chờ thêm bản đầy đủ tối đa chừng này. */
    static final long DRAFT_GRACE_MS = 12 * 60_000L;
    /** Không thấy video sau chừng này → nhắc Muse làm luôn (một lần). */
    static final long NUDGE_AFTER_MS = 4 * 60_000L;
    static final int CHUNK = 2 * 1024 * 1024;

    final Config config;
    final MuseAccounts accounts;
    private final ark.service.muse.MuseMailboxes mailboxes;
    /** Chrome của từng tài khoản (id → Chrome). */
    private final Map<String, ChromeCdp> chromes = new ConcurrentHashMap<>();
    /** Đoạn chat đã đếm lượt video (theo dõi tiếp đoạn chat cũ không đếm lần 2). */
    private final java.util.Set<String> countedThreads = ConcurrentHashMap.newKeySet();
    /** Khoá mở / đóng Chrome theo từng tài khoản (trước đây khoá chung → Đăng nhập tất cả phải chờ nhau). */
    private final Map<String, Object> chromeLocks = new ConcurrentHashMap<>();
    /** Chép Urban VPN mỗi lần một hồ sơ (đọc chung bản lưu, tránh hai lượt cùng đóng / chép hồ sơ mẫu). */
    private static final Object CLONE_LOCK = new Object();

    private Object lockOf(String acct) {
        return chromeLocks.computeIfAbsent(acct, k -> new Object());
    }

    private boolean firstCount(String threadUrl) {
        return threadUrl == null || countedThreads.add(threadUrl);
    }

    // các phần tách riêng (25/12/2026)
    final MusePage pageSteps = new MusePage(this);
    private final MuseLoginSteps loginSteps = new MuseLoginSteps(this);
    private final MuseAccountPicker picker = new MuseAccountPicker(this);
    /** Số clip đang chạy trên từng tài khoản. */
    final Map<String, Integer> inFlight = new HashMap<>();
    /** Tài khoản hàng chờ đang tự đăng nhập ({@link MuseRotation}). */
    final java.util.Set<String> rotating = ConcurrentHashMap.newKeySet();

    /** Hàng chờ: các tài khoản được mở Chrome / chia clip (tối đa museActiveLimit); null = chưa tính. */
    volatile java.util.Set<String> activeSet;
    private final Map<String, Integer> working = new ConcurrentHashMap<>();
    private final Map<String, Long> manualAt = new ConcurrentHashMap<>();

    private void enter(String acct) {
        working.merge(acct, 1, Integer::sum);
    }

    private void exit(String acct) {
        working.computeIfPresent(acct, (k, v) -> v > 1 ? v - 1 : null);
    }

    /** Đang đăng nhập / cài đặt, hoặc người dùng vừa tự mở Chrome (15 phút) → hàng chờ không đụng tới. */
    boolean working(String acct) {
        return working.containsKey(acct) || rotating.contains(acct) || manualAt.getOrDefault(acct, 0L) > System.currentTimeMillis() - 15 * 60_000L;
    }

    boolean chromeOpen(String acct) {
        return running(acct);
    }

    /**
     * Tính lại nhóm tài khoản được dùng: đã đăng nhập, còn lượt; ưu tiên tài khoản đang chạy clip, rồi Chrome đang mở, rồi thêm
     * sớm nhất. Lấy đủ museActiveLimit – các tài khoản đã đăng nhập còn lại đóng Chrome chờ tới lượt.
     */
    java.util.Set<String> computeActiveSet() {
        List<MuseAccounts.Account> c = new ArrayList<>();
        for (MuseAccounts.Account a : accounts.all()) if (MuseAccounts.active(a)) c.add(a);
        Map<String, Boolean> busyNow = new HashMap<>();
        Map<String, Boolean> open = new HashMap<>();
        for (MuseAccounts.Account a : c) {
            busyNow.put(a.id, busy(a.id));
            open.put(a.id, busyNow.get(a.id) || running(a.id));
        }
        c.sort(java.util.Comparator.comparing((MuseAccounts.Account a) -> !busyNow.get(a.id)).thenComparing(a -> !open.get(a.id))
                .thenComparingLong(a -> a.createdAt > 0 ? a.createdAt : Long.MAX_VALUE).thenComparing(a -> a.id));
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (int i = 0; i < Math.min(config.museActiveLimit(), c.size()); i++) out.add(c.get(i).id);
        return out;
    }

    /** Bật hàng chờ: chỉ tài khoản trong nhóm đang dùng mới được mở Chrome / chia clip. */
    boolean usable(String acct) {
        if (!config.museRotate()) return true;
        java.util.Set<String> s = activeSet;
        if (s == null) activeSet = s = computeActiveSet();
        return s.contains(acct);
    }

    /** Lúc tài khoản vừa nhận / trả clip (để đóng Chrome khi rảnh lâu). */
    final Map<String, Long> lastUsed = new ConcurrentHashMap<>();
    /** Không chạy clip nào chừng này thì đóng Chrome của tài khoản cho đỡ RAM; cần chạy thì app tự mở lại. */
    static final long IDLE_CLOSE_MS = 3 * 60_000L;

    /** Tài khoản đang có clip chạy. */
    boolean busy(String acct) {
        synchronized (inFlight) {
            return inFlight.getOrDefault(acct, 0) > 0;
        }
    }

    /** Hàng chờ còn tài khoản sắp đăng nhập (đang đăng nhập / đang chờ) → clip nên chờ thay vì báo hết lượt. */
    boolean rotationPending() {
        if (!config.museRotate()) return false;
        if (!rotating.isEmpty()) return true;
        for (MuseAccounts.Account a : accounts.all()) if (MuseAccounts.waiting(a)) return true;
        return false;
    }

    /** Tóm tắt hàng chờ cho trang Muse. */
    Map<String, Object> rotationSummary() {
        int active = 0, standby = 0, waiting = 0, spent = 0, failed = 0;
        for (MuseAccounts.Account a : accounts.all()) {
            if (rotating.contains(a.id)) continue;
            if (MuseAccounts.active(a)) {
                if (usable(a.id)) active++;
                else standby++;
            }
            else if (MuseAccounts.waiting(a)) waiting++;
            else if (a.enabled && MuseAccounts.exhausted(a)) spent++;
            else if (a.enabled && a.failed) failed++;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("on", config.museRotate());
        m.put("limit", config.museActiveLimit());
        m.put("parallel", config.museRotateParallel());
        m.put("active", active);
        m.put("standby", standby);
        m.put("loggingIn", rotating.size());
        m.put("waiting", waiting);
        m.put("spent", spent);
        m.put("failed", failed);
        return m;
    }

    /** Trạng thái hàng chờ của một tài khoản: dang-nhap / het-luot / loi / dang-dung / cho; null = ngoài hàng chờ. */
    String queueState(MuseAccounts.Account a) {
        if (!a.enabled) return null;
        if (rotating.contains(a.id)) return "dang-nhap";
        if (MuseAccounts.exhausted(a)) return "het-luot";
        if (a.failed) return "loi";
        if (a.cookieApplied) return usable(a.id) ? "dang-dung" : "san-sang";
        return MuseAccounts.waiting(a) ? "cho" : null;
    }

    // ---------- Chrome theo tài khoản ----------

    /** Chrome của tài khoản (gắn vào Chrome đang mở với hồ sơ đó, không có thì mở mới). */
    public ChromeCdp browser(String acct) throws Exception {
        synchronized (lockOf(acct)) { // khoá riêng từng tài khoản: nhiều tài khoản mở Chrome cùng lúc được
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
        enter(acct); // hàng chờ không đóng / xoá hồ sơ đang đăng nhập
        try {
            return setup0(acct);
        } finally {
            exit(acct);
        }
    }

    private Map<String, Object> setup0(String acct) throws Exception {
        Map<String, Object> r = new LinkedHashMap<>();
        MuseAccounts.Account a = accounts.get(acct);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản Muse " + acct);
        String label = a.name != null ? a.name : acct;
        List<String> steps = new ArrayList<>();
        if (ensureOwnProfile(acct)) steps.add("Hồ sơ Chrome cũ (của tài khoản đã xoá) – đã thay hồ sơ mới");
        boolean netOk;
        if (hasProxy(acct)) {
            closeBrowser(acct); // Chrome đang mở không qua proxy → mở lại để nhận proxy
            Thread.sleep(800);
            browser(acct);
            String c;
            String tab = pageSteps.openTab(acct, "about:blank");
            try (ChromeCdp.Session s = pageSteps.page(acct, tab)) {
                c = picker.exitCountry(acct, s, steps::add, label);
            } finally {
                pageSteps.closeTarget(acct, tab);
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
            boolean byOtp = ark.service.muse.MuseMailboxes.canLogin(a);
            if (!byCookie && !byOtp) {
                steps.add("Không có cookie / email + hộp thư (link OTP hoặc Hotmail) – đăng nhập tay trong Chrome");
            } else {
                try {
                    logged = byCookie ? applyCookie(acct, a.cookie) : loginWithMail(acct);
                } catch (Exception e) {
                    steps.add("Lỗi đăng nhập: " + ark.exception.GlobalExceptionHandler.describe(e));
                }
                accounts.setCookieApplied(acct, logged, logged ? null : "Đăng nhập chưa được – bấm Tự làm lại");
                steps.add(logged ? "Đã đăng nhập" + (byCookie ? " (cookie)" : a.hasHotmail() ? " (mã qua likemmo)" : " (tự nhập mã OTP)")
                        : "Đăng nhập chưa xong");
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
        manualAt.put(acct, System.currentTimeMillis()); // người dùng tự mở: hàng chờ không đóng Chrome này trong 15 phút
        ensureOwnProfile(acct);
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

    /** Đã cài Urban VPN trong hồ sơ Chrome của tài khoản chưa. */
    public boolean hasVpnExtension(String acct) {
        return MuseProfiles.hasVpn(acct);
    }

    /** Tên tài khoản có hồ sơ đã cài Urban VPN (mẫu để chép sang tài khoản khác); null nếu chưa có. */
    public String vpnTemplateName() {
        for (MuseAccounts.Account a : accounts.all()) if (MuseProfiles.hasVpn(a.id)) return a.email != null ? a.email : a.name;
        java.nio.file.Path p = MuseProfiles.vpnTemplate(accounts.all(), null);
        if (p != null && p.equals(MuseProfiles.vpnBackup())) return "bản lưu Urban VPN";
        return p == null ? null : p.getFileName().toString();
    }

    /**
     * Tự cài Urban VPN cho hồ sơ MỚI của tài khoản bằng cách chép từ một hồ sơ đã cài (bỏ bước "Thêm vào Chrome").
     * Chỉ chép vào hồ sơ chưa dùng (chưa có Default) để không làm mất đăng nhập của hồ sơ đang có. Best-effort.
     *
     * @return true nếu sau khi xong hồ sơ đã có Urban VPN
     */
    public boolean cloneVpn(String acct) {
        return cloneVpn(acct, true);
    }

    /** {@code mayCloseTemplate=false}: Chrome của hồ sơ mẫu đang mở thì bỏ qua (không tắt ngang lúc đang chạy), để lần Tự làm chép sau. */
    public boolean cloneVpn(String acct, boolean mayCloseTemplate) {
        try {
          synchronized (CLONE_LOCK) {
            if (hasVpnExtension(acct)) return true;
            if (MuseProfiles.used(acct)) return false; // hồ sơ đã dùng → không đụng (cài tay)
            // Ưu tiên bản lưu muse-vpn-template (không bao giờ có Chrome mở) → nhiều tài khoản tự làm cùng lúc không phải
            // tắt Chrome của tài khoản mẫu đang chạy. Chưa có bản lưu thì đóng hồ sơ mẫu một lần, chép ra bản lưu.
            java.nio.file.Path backup = MuseProfiles.vpnBackup();
            boolean fromBackup = MuseProfiles.hasVpn(backup);
            java.nio.file.Path src = fromBackup ? backup : MuseProfiles.vpnTemplate(accounts.all(), acct);
            if (src == null) return false; // chưa có hồ sơ mẫu nào cài VPN
            if (!fromBackup && !mayCloseTemplate && MuseProfiles.running(src)) return false;
            closeBrowser(acct);
            if (!fromBackup) {
                MuseProfiles.close(src); // đóng Chrome mẫu để chép LevelDB không bị khoá
                Thread.sleep(1200);
                MuseProfiles.saveBackup(src);
            }
            MuseProfiles.copyVpn(src, acct);
            boolean ok = hasVpnExtension(acct);
            log.info("Chép Urban VPN cho {} từ {}: {}", acct, src.getFileName(), ok ? "xong" : "chưa thấy ext");
            return ok;
          }
        } catch (Exception e) {
            log.warn("Chép VPN cho {} lỗi: {}", acct, e.toString());
            return false;
        }
    }

    /** Xoá các hồ sơ Chrome thừa (không thuộc tài khoản nào); trả [số đã xoá, số còn sót vì file bị khoá]. */
    public int[] cleanOrphanProfiles() {
        int ok = 0, left = 0;
        for (java.nio.file.Path p : MuseProfiles.orphans(accounts.all())) {
            if (MuseProfiles.deleteDirFully(p)) ok++;
            else left++;
        }
        return new int[] {ok, left};
    }

    /**
     * Tài khoản chưa đăng nhập mà hồ sơ Chrome có từ trước khi thêm tài khoản (hồ sơ của tài khoản đã xoá ở bản cũ, còn nhớ
     * đăng nhập Muse của người khác) → giữ lại Urban VPN làm mẫu, xoá hồ sơ cũ, tạo hồ sơ mới.
     *
     * @return true nếu vừa thay hồ sơ
     */
    public boolean ensureOwnProfile(String acct) {
        MuseAccounts.Account a = accounts.get(acct);
        if (a == null || a.cookieApplied || !MuseProfiles.stale(acct, a.createdAt)) return false;
        closeBrowser(acct);
        MuseProfiles.keepVpn(acct);
        boolean gone = MuseProfiles.deleteDirFully(MuseProfiles.dir(acct));
        MuseProfiles.create(acct);
        log.info("Muse {}: hồ sơ Chrome cũ (trước khi thêm tài khoản) → {}", acct, gone ? "đã thay hồ sơ mới" : "chưa xoá hết (file bị khoá)");
        return gone;
    }

    /** Tài khoản mới: tạo hồ sơ Chrome ngay, chép sẵn Urban VPN nếu hồ sơ mẫu đang không mở. */
    public void createProfile(String acct) {
        MuseProfiles.create(acct);
        cloneVpn(acct, false);
    }

    /**
     * Xoá tài khoản cùng hồ sơ Chrome của nó. Tài khoản đang tạo video thì không xoá.
     *
     * @return tên các tài khoản chưa xoá được hồ sơ (file bị khoá) hoặc đang bận
     */
    public List<String> deleteAccounts(java.util.Collection<String> ids) {
        List<String> problems = new ArrayList<>();
        for (String id : ids) {
            MuseAccounts.Account a = accounts.get(id);
            if (a == null) continue;
            String label = a.email != null ? a.email : a.name;
            synchronized (inFlight) {
                if (inFlight.getOrDefault(id, 0) > 0) {
                    problems.add(label + " (đang tạo video – dừng dự án rồi xoá)");
                    continue;
                }
            }
            closeBrowser(id);
            accounts.remove(id);
            if (!MuseProfiles.delete(id)) problems.add(label + " (hồ sơ còn file bị khoá: " + MuseProfiles.dir(id) + ")");
        }
        return problems;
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
        if (MuseProfiles.vpnTemplate(accounts.all(), acct) == null) {
            r.put("vpnInstalled", false);
            r.put("vpnHint", "Chưa có hồ sơ nào cài Urban VPN để làm mẫu – mở Chrome một tài khoản, cài Urban VPN (chọn US) rồi thử lại.");
            return r;
        }
        MuseAccounts.Account a = accounts.get(acct);
        Path dir = MuseAccounts.profileDir(acct);
        boolean used = MuseProfiles.used(acct);
        boolean canRelogin = a != null && ((a.cookie != null && !a.cookie.isBlank()) || ark.service.muse.MuseMailboxes.canLogin(a));
        if (used && !canRelogin) {
            r.put("vpnInstalled", false);
            r.put("vpnHint", "Hồ sơ đã đăng nhập nhưng không có cookie / email+OTP để đăng nhập lại – mở Chrome tài khoản này cài Urban VPN bằng tay.");
            return r;
        }
        if (used) { // tạo lại hồ sơ: xoá hồ sơ cũ (sẽ đăng nhập lại sau khi có VPN)
            closeBrowser(acct);
            Thread.sleep(1000);
            MuseProfiles.deleteDir(dir);
        }
        boolean cloned = cloneVpn(acct);
        r.put("vpnInstalled", cloned);
        if (cloned && used) {
            boolean ok;
            if (a.cookie != null && !a.cookie.isBlank()) ok = applyCookie(acct, a.cookie);
            else ok = loginWithMail(acct);
            accounts.setCookieApplied(acct, ok, ok ? null : "Cài VPN xong nhưng đăng nhập lại chưa được – bấm Đăng nhập lại");
            r.put("loggedIn", ok);
        }
        return r;
    }

    /** Trang popup của Urban VPN (có nút nối). */
    private static final String VPN_POPUP = "chrome-extension://" + MuseProfiles.VPN_EXT + "/popup/index.html";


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
            tab = pageSteps.openTab(acct, VPN_POPUP);
            try (ChromeCdp.Session s = pageSteps.page(acct, tab)) {
                MusePage.keepActive(s);
                if (MuseLoginSteps.egressIs(s, want)) { picker.noteIp(acct, s); return true; } // đã nối sẵn
                MuseLoginSteps.waitEval(s, "document.querySelector('.play-button')", 20_000);
                for (int k = 0; k < 4; k++) {
                    String st = String.valueOf(s.eval("(document.querySelector('.connection-state__status-text') || {}).textContent"));
                    if (st == null || st.isBlank() || st.equalsIgnoreCase("Not connected")) {
                        s.eval("document.querySelector('.play-button') && document.querySelector('.play-button').click()");
                    }
                    long end = System.currentTimeMillis() + 15_000L;
                    while (System.currentTimeMillis() < end) {
                        if (MuseLoginSteps.egressIs(s, want)) { picker.noteIp(acct, s); return true; }
                        Thread.sleep(2500);
                    }
                }
                boolean ok = MuseLoginSteps.egressIs(s, want);
                if (ok) picker.noteIp(acct, s);
                return ok;
            }
        } finally {
            pageSteps.closeTarget(acct, tab);
        }
    }

    /** Bật VPN cho mọi tài khoản đã có extension; trả [số nối được, tổng thử]. */
    public int[] connectVpnAll(Consumer<String> say) throws Exception {
        List<MuseAccounts.Account> todo = new ArrayList<>();
        for (MuseAccounts.Account a : accounts.all()) if (a.enabled && hasVpnExtension(a.id) && usable(a.id)) todo.add(a);
        if (todo.isEmpty()) return new int[] {0, 0};
        // Bật cùng lúc tối đa 4 tài khoản (mỗi tài khoản một Chrome riêng) thay vì lần lượt
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(Math.min(6, todo.size()));
        java.util.concurrent.atomic.AtomicInteger ok = new java.util.concurrent.atomic.AtomicInteger();
        try {
            List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
            for (MuseAccounts.Account a : todo) fs.add(pool.submit(() -> {
                say.accept("Đang bật VPN cho " + a.name + "…");
                try {
                    if (connectVpn(a.id)) ok.incrementAndGet();
                } catch (Exception e) {
                    log.warn("Bật VPN {} lỗi: {}", a.id, e.toString());
                }
            }));
            for (java.util.concurrent.Future<?> f : fs) f.get();
        } finally {
            pool.shutdownNow();
        }
        return new int[] {ok.get(), todo.size()};
    }

    /** Mở Chrome của mọi tài khoản bật để người dùng cài Urban VPN; trả số cửa sổ đã mở. */
    public int openAllForVpn() throws Exception {
        int n = 0;
        for (MuseAccounts.Account a : accounts.all()) {
            if (!a.enabled || !usable(a.id)) continue; // hàng chờ: chỉ mở nhóm đang dùng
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
        enter(acct); // hàng chờ không đóng / xoá hồ sơ đang đăng nhập
        try {
            return applyCookie0(acct, cookieStr);
        } finally {
            exit(acct);
        }
    }

    private boolean applyCookie0(String acct, String cookieStr) throws Exception {
        List<Map<String, Object>> cookies = MuseLoginSteps.parseCookies(cookieStr);
        if (cookies.isEmpty()) throw new IllegalArgumentException("Không đọc được cookie (cần chuỗi dạng hatch_sess=…)");
        ensureOwnProfile(acct);
        cloneVpn(acct); // hồ sơ mới: tự cài Urban VPN trước khi mở
        ChromeCdp c = browser(acct);
        String tab = null;
        try {
            tab = pageSteps.openTab(acct, HOME);
            try (ChromeCdp.Session s = pageSteps.page(acct, tab)) {
                MusePage.keepActive(s);
                s.send("Network.enable", Map.of());
                for (Map<String, Object> ck : cookies) s.send("Network.setCookie", ck);
                s.send("Page.navigate", Map.of("url", HOME), 30);
                boolean ok = MusePage.waitComposer(s, 45_000) != null;
                if (ok) loginSteps.reloadMuseTabs(acct, tab); // các tab muse.ai mở từ trước (lúc chưa có cookie) → tải lại cho hiện đăng nhập
                return ok;
            }
        } finally {
            pageSteps.closeTarget(acct, tab);
        }
    }

    /**
     * Đăng nhập tài khoản bằng email + mã gửi về hộp thư. Mở muse.ai → nhập email → Muse gửi mã → app đọc mã (Hotmail qua
     * likemmo, hoặc link hộp thư tạm bên bán – {@link ark.service.muse.MuseMailboxes}) → nhập mã. Không mật khẩu Muse.
     */
    public boolean loginWithMail(String acct) throws Exception {
        enter(acct); // hàng chờ không đóng / xoá hồ sơ đang đăng nhập
        try {
            return loginWithMail0(acct);
        } finally {
            exit(acct);
        }
    }

    private boolean loginWithMail0(String acct) throws Exception {
        MuseAccounts.Account a = accounts.get(acct);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản Muse " + acct);
        String email = a.email;
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Thiếu email để đăng nhập bằng mã");
        ark.service.muse.OtpMailbox inbox = mailboxes.forAccount(a, url -> loginSteps.readJsonInChrome(acct, url));
        ensureOwnProfile(acct);
        if (inbox == null) throw new IllegalArgumentException("Tài khoản chưa có hộp thư đọc mã (link hộp thư tạm, hoặc Hotmail email|pass|refresh_token|client_id)");
        cloneVpn(acct); // hồ sơ mới: tự cài Urban VPN trước khi mở
        ChromeCdp c = browser(acct);
        String tab = null;
        try {
            tab = pageSteps.openTab(acct, HOME);
            try (ChromeCdp.Session s = pageSteps.page(acct, tab)) {
                MusePage.keepActive(s);
                IOException last = null;
                for (int attempt = 1; attempt <= 3; attempt++) { // Muse hay báo "login session expired" → tải lại rồi làm lại
                    if (attempt > 1) {
                        s.send("Page.navigate", Map.of("url", HOME), 30);
                        Thread.sleep(3000);
                    }
                    try {
                        if (loginSteps.otpAttempt(acct, s, email, inbox)) {
                            loginSteps.reloadMuseTabs(acct, tab);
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
            pageSteps.closeTarget(acct, tab);
        }
    }

    /** muse.ai báo phiên đăng nhập hết hạn, phải tải lại trang. */
    static final class SessionExpired extends IOException {
        SessionExpired() {
            super("Muse: phiên đăng nhập hết hạn");
        }
    }

    /** Trang đăng nhập Muse báo hết phiên ("Your login session expired. Refresh the page…"). */
    static final String EXPIRED_JS = "/login session (has )?expired|session (has )?expired|refresh the page to try again"
            + "|phiên (đăng nhập )?(đã )?hết hạn|tải lại trang/i.test(document.body.innerText)";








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
            target = pageSteps.openTab(acct, HOME);
            try (ChromeCdp.Session s = pageSteps.page(acct, target)) {
                return MusePage.waitComposer(s, 45_000) != null;
            }
        } finally {
            pageSteps.closeTarget(acct, target);
        }
    }

    /** Trạng thái chung + từng tài khoản (check=true: kiểm tra đăng nhập từng tài khoản đang mở Chrome – chậm). */
    public Map<String, Object> status(boolean check) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("proxy", config.museProxy());
        m.put("maxParallel", config.museMaxParallel());
        m.put("limit", config.museVideoLimit());
        m.put("cooldownHours", config.museCooldownHours());
        m.put("vpnTemplate", vpnTemplateName());
        m.put("orphanProfiles", MuseProfiles.orphans(accounts.all()).size());
        m.put("rotation", rotationSummary());
        List<Map<String, Object>> list = new ArrayList<>();
        for (MuseAccounts.Account a : accounts.all()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", a.id);
            x.put("name", a.name);
            x.put("email", a.email);
            x.put("otpUrl", a.otpUrl);
            x.put("hasCookie", a.cookie != null && !a.cookie.isBlank());
            x.put("hasHotmail", a.hasHotmail());
            x.put("cookieApplied", a.cookieApplied);
            x.put("queue", queueState(a));
            x.put("hasProfile", java.nio.file.Files.exists(MuseProfiles.dir(a.id)));
            x.put("hasVpn", hasVpnExtension(a.id));
            x.put("enabled", a.enabled);
            x.put("createdAt", a.createdAt > 0 ? a.createdAt : null);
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
        synchronized (lockOf(acct)) {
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
     * @param scope  bọc lúc gửi, nhận mã {@link #token} ngay khi gửi xong (lưu vào clip để theo dõi tiếp)
     */
    public Result generate(String prompt, List<Path> images, int seconds, String ratio, String resume, Path target,
                           Consumer<String> say, ark.service.access.SendScope scope, BooleanSupplier cancelled) throws Exception {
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
                acct = picker.acquire(skip, say, cancelled);
                threadUrl = null;
            }
            MuseAccounts.Account info = accounts.get(acct);
            String label = info == null ? "Muse " + acct : info.name;
            String tab = null;
            try {
                tab = pageSteps.openTab(acct, threadUrl != null ? threadUrl : NEW_THREAD);
                try (ChromeCdp.Session s = pageSteps.page(acct, tab)) {
                    MusePage.keepActive(s);
                    if (MusePage.waitComposer(s, 60_000) == null) {
                        accounts.setNote(acct, "Chưa đăng nhập");
                        throw new NotLoggedIn(label);
                    }
                    if (threadUrl == null) {
                        picker.requireCountry(acct, s, label, say, cancelled);
                        if (small == null) small = images.isEmpty() ? List.of() : MusePage.shrink(images, say);
                        if (!small.isEmpty()) MusePage.attach(s, small, say);
                        say.accept("Đang gửi prompt lên " + label + (regionTries > 0 ? " (lần " + (regionTries + 1) + ")" : "") + "…");
                        String who = acct;
                        String[] url = new String[1];
                        scope.send(() -> {
                            MusePage.send(s, MusePage.wrap(prompt, images.size(), seconds, ratio));
                            MusePage.waitDelivered(s, say);
                            url[0] = String.valueOf(s.eval("location.href"));
                            return token(who, url[0]);
                        });
                        threadUrl = url[0];
                    } else {
                        say.accept("Theo dõi tiếp đoạn chat " + label + ": " + threadUrl);
                    }
                    java.util.concurrent.atomic.AtomicBoolean made = new java.util.concurrent.atomic.AtomicBoolean();
                    Result r;
                    try {
                        r = pageSteps.waitAndDownload(acct, tab, s, seconds, target, say, cancelled, threadUrl, made);
                    } catch (Exception e) {
                        // 25/12/2026: Muse đã làm ra video (tốn lượt tuần) nhưng tải / mở trình xem lỗi, quá giờ, bấm Dừng → vẫn đếm
                        // lượt, nếu không app chia quá 5 video/tuần cho tài khoản này
                        if (made.get() && firstCount(threadUrl)) accounts.countVideo(acct, config.museVideoLimit(), config.museCooldownMs());
                        throw e;
                    }
                    if (firstCount(threadUrl)) accounts.countVideo(acct, config.museVideoLimit(), config.museCooldownMs());
                    if (info != null && "Chưa đăng nhập".equals(info.note)) accounts.setNote(acct, null);
                    picker.release(acct);
                    return r;
                }
            } catch (QuotaReached e) {
                accounts.markExhausted(acct, config.museCooldownMs(), "Hết lượt: Muse báo hết lượt tạo video của tuần");
                say.accept(label + " hết lượt tạo video của tuần – nghỉ tài khoản này, chuyển sang tài khoản khác…");
                skip.add(acct);
                picker.release(acct);
                acct = null;
            } catch (NotLoggedIn e) {
                if (threadUrl != null) { // clip đã gửi ở tài khoản này: đăng nhập lại để lấy video, không gửi sang tài khoản khác
                    picker.release(acct);
                    throw new IOException(e.getMessage() + " – đăng nhập lại tài khoản này ở trang Muse, app lấy tiếp video đã gửi", e);
                }
                // hàng chờ: mất đăng nhập → đưa lại vào hàng chờ (tự đăng nhập lại; lỗi 2 lần thì xoá hồ sơ, bỏ qua)
                if (config.museRotate() && info != null && MuseAccounts.canRotate(info)) accounts.markFailed(acct, "Mất đăng nhập lúc tạo video");
                say.accept(e.getMessage() + " – thử tài khoản khác…");
                skip.add(acct);
                picker.release(acct);
                acct = null;
            } catch (RegionBlocked e) {
                // Muse chặn theo khu vực (IP VPN lúc đó không được nhận là Mỹ): gửi lại ở đoạn chat mới sau 1 phút
                if (++regionTries >= REGION_RETRIES) {
                    picker.release(acct);
                    throw new IOException("Muse chặn tạo video theo khu vực " + regionTries + " lần liền (IP VPN không được nhận là Mỹ) – đổi server Urban VPN "
                            + "(chọn United States khác) trong Chrome của " + label + " rồi chạy lại clip. Đoạn chat cuối: " + threadUrl);
                }
                say.accept(label + ": Muse báo không khả dụng ở khu vực này (lần " + regionTries + ") – 60s sau gửi lại ở đoạn chat mới…");
                threadUrl = null;
                try {
                    MusePage.sleepUnlessCancelled(60_000, cancelled);
                } catch (InterruptedException | RuntimeException stop) { // bấm Dừng lúc đang chờ: trả tài khoản (trước đây kẹt "đang chạy" mãi)
                    picker.release(acct);
                    throw stop;
                }
            } catch (Exception e) {
                picker.release(acct);
                throw e;
            } finally {
                pageSteps.closeTarget(acct, tab);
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
    static final String QUOTA_JS = "(() => { const t = document.body.innerText;"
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
    static final String REGION_BLOCKED_JS = "(() => { const t = (document.querySelector('[role=log]') || document.body).innerText.slice(-2500);"
            + " return " + REGION_BLOCKED_RE + ".test(t) })()";






    // ---------- các bước trên trang ----------




    /** Cạnh dài tối đa của ảnh gửi Muse (ảnh gốc 5–10 MB qua VPN tải rất chậm → "Still sending"). */
    static final int MAX_SIDE = 1600;




    /** Muse báo tin nhắn chưa tới máy chủ ("Delivery not confirmed" / "chưa gửi được"). */
    static final String UNDELIVERED = "/delivery not confirmed|not delivered|couldn.t send|failed to send|chưa gửi được|không gửi được|gửi không thành công/i"
            + ".test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))";

    /** JS tìm ô nhắn tin (textarea đang hiện, không nằm trong hộp thoại). */
    static final String COMPOSER = "[...document.querySelectorAll('textarea')].find(t => t.offsetParent && !t.closest('[role=dialog]'))";





    /** Tên các file .mp4 Muse đã gửi trong đoạn chat (theo nhãn nút video). */
    static final String VIDEO_NAMES = "[...new Set([...document.querySelectorAll('[aria-label*=\".mp4\"]')]"
            + ".map(b => (b.getAttribute('aria-label').match(/([^\\s\\/]+\\.mp4)/) || [])[1]).filter(Boolean))]";






    /** JS: các video ≥640px đã tải xong trên trang: [src, giây, rộng, cao]. */
    static final String INLINE_VIDEOS = "[...document.querySelectorAll('video')].filter(v => v.videoWidth >= 640 && isFinite(v.duration)"
            + " && v.duration > 0 && (v.currentSrc || v.src)).map(v => [v.currentSrc || v.src, v.duration, v.videoWidth, v.videoHeight])";

    /** JS tìm video lớn nhất đang có trên trang (trình xem), bỏ ảnh động avatar. */
    static final String BIG_VIDEO = "[...document.querySelectorAll('video')].filter(v => v.videoWidth > 0 && (v.currentSrc || v.src))"
            + ".sort((a, b) => b.videoWidth * b.videoHeight - a.videoWidth * a.videoHeight || b.duration - a.duration)[0]";


}
