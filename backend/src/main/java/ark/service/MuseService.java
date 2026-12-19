package ark.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.integration.byteplus.Json;
import ark.service.veo.ChromeCdp;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Muse (muse.ai) – tạo video bằng tài khoản Muse của người dùng.
 *
 * <p>Muse không có API: tin nhắn đi qua WebSocket mã hoá (Noise) tới hạ tầng Meta AI, nên app không gửi thẳng được. App mở
 * một Chrome riêng (hồ sơ ~/.studio-tool/muse-chrome, người dùng đăng nhập một lần, có thể đi qua proxy Mỹ) và với mỗi clip:
 * mở đoạn chat phụ mới (muse.ai/thread/new) → gắn ảnh tham chiếu vào ô file → dán prompt → Enter → chờ video .mp4 xuất hiện
 * → mở trình xem, đọc blob video → ghi file.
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
    private ChromeCdp chrome;
    private Semaphore slots;
    private int slotCount;

    /** Hồ sơ Chrome riêng của Muse (giữ đăng nhập). */
    public static Path profileDir() {
        return Path.of(System.getProperty("user.home"), ".studio-tool", "muse-chrome");
    }

    /** Chrome Muse đang chạy (mở mới nếu chưa có / đã tắt). */
    public synchronized ChromeCdp browser() throws Exception {
        if (chrome != null && chrome.alive()) return chrome;
        ChromeCdp attached = ChromeCdp.attach(profileDir()); // Chrome Muse người dùng đang mở (đăng nhập / extension VPN)
        if (attached != null) {
            chrome = attached;
            return chrome;
        }
        try {
            chrome = ChromeCdp.launch(profileDir(), HOME, config.museProxy(), true, false);
            return chrome;
        } catch (IllegalStateException e) {
            // Chrome tự khởi động lại thành tiến trình mới (hồ sơ mới / có extension) nên tiến trình app mở tắt ngay:
            // tiến trình mới vẫn ghi cổng DevTools → gắn vào nó
            log.info("Chrome Muse tự khởi động lại ({}), gắn vào tiến trình mới", e.getMessage());
            for (int i = 0; i < 30; i++) {
                Thread.sleep(500);
                attached = ChromeCdp.attach(profileDir());
                if (attached != null) {
                    chrome = attached;
                    return chrome;
                }
            }
            throw e;
        }
    }

    /** Mở Chrome Muse cho người dùng đăng nhập (mở thêm một tab muse.ai nếu Chrome đã chạy). */
    public Map<String, Object> openForLogin() throws Exception {
        boolean running;
        synchronized (this) {
            running = chrome != null && chrome.alive();
        }
        ChromeCdp c = browser();
        if (running) {
            try (ChromeCdp.Session b = c.browser()) {
                b.send("Target.createTarget", Map.of("url", HOME));
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opened", true);
        m.put("proxy", config.museProxy());
        return m;
    }

    /** Đã đăng nhập chưa: mở muse.ai trong tab tạm, có ô nhắn tin = đã đăng nhập. */
    public Map<String, Object> status() throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("proxy", config.museProxy());
        m.put("maxParallel", config.museMaxParallel());
        synchronized (this) {
            m.put("running", chrome != null && chrome.alive());
        }
        if (!Boolean.TRUE.equals(m.get("running"))) {
            m.put("loggedIn", null);
            return m;
        }
        // Tab muse.ai đang mở sẵn có ô nhắn tin = đã đăng nhập (không cần mở tab mới)
        for (Map<String, Object> p : browser().pages()) {
            if (!String.valueOf(p.get("url")).startsWith(HOME)) continue;
            try (ChromeCdp.Session s = ChromeCdp.Session.connect(String.valueOf(p.get("ws")))) {
                if (Boolean.TRUE.equals(s.eval("!!document.querySelector('textarea')"))) {
                    m.put("loggedIn", true);
                    return m;
                }
            } catch (Exception ignored) {
                // tab đang bận, thử cách dưới
            }
        }
        String target = null;
        try {
            target = openTab(HOME);
            try (ChromeCdp.Session s = page(target)) {
                m.put("loggedIn", waitComposer(s, 45_000) != null);
            }
        } finally {
            closeTarget(target);
        }
        return m;
    }

    public void closeBrowser() {
        synchronized (this) {
            if (chrome != null) chrome.close();
            chrome = null;
        }
    }

    /** Kết quả một clip Muse: đường dẫn đoạn chat (để theo dõi tiếp) và thông tin video. */
    public record Result(String threadUrl, double seconds, int width, int height) {}

    /**
     * Gửi một clip lên Muse và chờ video về {@code target}.
     *
     * @param threadUrl null = đoạn chat mới; khác null = theo dõi tiếp đoạn chat đã gửi (app khởi động lại)
     * @param onSent    nhận đường dẫn đoạn chat ngay khi gửi xong (lưu vào clip để theo dõi tiếp)
     */
    public Result generate(String prompt, List<Path> images, int seconds, String ratio, String threadUrl, Path target,
                           Consumer<String> say, Consumer<String> onSent, BooleanSupplier cancelled) throws Exception {
        Semaphore sem = slots();
        say.accept("Chờ lượt Muse (tối đa " + slotCount + " clip cùng lúc)…");
        sem.acquire();
        try {
            List<Path> small = null;
            for (int attempt = 1; ; attempt++) {
                String tab = null;
                try {
                    tab = openTab(threadUrl != null ? threadUrl : NEW_THREAD);
                    try (ChromeCdp.Session s = page(tab)) {
                        keepActive(s);
                        if (waitComposer(s, 60_000) == null) {
                            throw new IllegalStateException("Chưa đăng nhập Muse – vào Cài đặt › Muse bấm \"Mở Chrome Muse\" và đăng nhập (bật VPN Mỹ nếu cần)");
                        }
                        if (threadUrl == null) {
                            requireCountry(s, say, cancelled);
                            if (small == null) small = images.isEmpty() ? List.of() : shrink(images, say);
                            if (!small.isEmpty()) attach(s, small, say);
                            say.accept("Đang gửi prompt lên Muse" + (attempt > 1 ? " (lần " + attempt + ")" : "") + "…");
                            send(s, wrap(prompt, images.size(), seconds, ratio));
                            waitDelivered(s, say);
                            threadUrl = String.valueOf(s.eval("location.href"));
                            onSent.accept(threadUrl);
                        } else {
                            say.accept("Theo dõi tiếp đoạn chat Muse " + threadUrl);
                        }
                        return waitAndDownload(tab, s, seconds, target, say, cancelled, threadUrl);
                    }
                } catch (RegionBlocked e) {
                    // Muse chặn theo khu vực (IP VPN lúc đó không được nhận là Mỹ): gửi lại ở đoạn chat mới sau 1 phút
                    if (attempt >= REGION_RETRIES) {
                        throw new IOException("Muse chặn tạo video theo khu vực " + attempt + " lần liền (IP VPN không được nhận là Mỹ) – đổi server Urban VPN "
                                + "(chọn United States khác) rồi chạy lại clip. Đoạn chat cuối: " + threadUrl);
                    }
                    say.accept("Muse báo không khả dụng ở khu vực này (lần " + attempt + ") – 60s sau gửi lại ở đoạn chat mới…");
                    threadUrl = null;
                    sleepUnlessCancelled(60_000, cancelled);
                } finally {
                    closeTarget(tab);
                }
            }
        } finally {
            sem.release();
        }
    }

    /** Số lần gửi lại khi Muse chặn theo khu vực. */
    private static final int REGION_RETRIES = 3;

    /** Muse trả lời "tạo video không khả dụng cho tài khoản ở khu vực của bạn". */
    static final class RegionBlocked extends IOException {
        RegionBlocked() {
            super("Muse: tạo video không khả dụng ở khu vực này");
        }
    }

    /** JS: tin nhắn cuối của Muse nói tạo video bị chặn theo khu vực. */
    static final String REGION_BLOCKED_RE = "/(not|isn.t|is not|unavailable)[^.]{0,60}(your|this) (region|country|area|location)"
            + "|không khả dụng[^.]{0,60}khu vực|khu vực của bạn[^.]{0,40}(chặn|không)/i";
    /** Chỉ đọc khung đoạn chat (role=log), không đọc danh sách việc bên phải (có tóm tắt của các clip khác). */
    private static final String REGION_BLOCKED_JS = "(() => { const t = (document.querySelector('[role=log]') || document.body).innerText.slice(-2500);"
            + " return " + REGION_BLOCKED_RE + ".test(t) })()";

    /** Quốc gia của IP mà Chrome Muse đang đi ra (qua extension VPN); null nếu không đọc được. */
    private static String exitCountry(ChromeCdp.Session s) {
        try {
            Object c = s.evalStrict("fetch('https://ipinfo.io/json', {cache: 'no-store'}).then(r => r.json()).then(j => j.country || null).catch(() => null)", 20);
            return c instanceof String str ? str : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Trước khi gửi: Chrome Muse phải ra IP đúng nước (mặc định US). Sai nước thì chờ người dùng bật lại VPN tối đa 5 phút. */
    private void requireCountry(ChromeCdp.Session s, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        String want = config.museCountry();
        if (want.isEmpty()) return;
        long end = System.currentTimeMillis() + 5 * 60_000L;
        while (true) {
            String c = exitCountry(s);
            if (c == null || want.equalsIgnoreCase(c)) return; // không đọc được IP thì cứ gửi (Muse sẽ tự báo nếu bị chặn)
            if (System.currentTimeMillis() > end) {
                throw new IOException("Chrome Muse đang ra IP " + c + " (cần " + want + ") – bật Urban VPN chọn United States trong Chrome Muse rồi chạy lại");
            }
            say.accept("⚠ Chrome Muse đang ra IP " + c + ", cần " + want + " – bật lại Urban VPN (United States); app chờ…");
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

    private synchronized Semaphore slots() {
        int n = config.museMaxParallel();
        if (slots == null || slotCount != n) {
            slots = new Semaphore(n, true);
            slotCount = n;
        }
        return slots;
    }

    private ChromeCdp.Session page(String targetId) throws Exception {
        for (int i = 0; i < 50; i++) {
            for (Map<String, Object> p : browser().pages()) {
                if (targetId.equals(p.get("id"))) return ChromeCdp.Session.connect(String.valueOf(p.get("ws")));
            }
            Thread.sleep(200);
        }
        throw new IOException("Không kết nối được tab Muse");
    }

    private void closeTarget(String targetId) {
        if (targetId == null) return;
        try (ChromeCdp.Session b = browser().browser()) {
            b.send("Target.closeTarget", Map.of("targetId", targetId));
        } catch (Exception e) {
            log.debug("Không đóng được tab Muse: {}", e.toString());
        }
    }

    /**
     * Mở tab hiển thị rồi điều hướng tới {@code url}. Tab nền bị Chrome giảm tốc / không dựng trang (Muse báo "Delivery not
     * confirmed", ô nhắn tin không hiện); tạo tab thẳng với url đôi khi kẹt ở about:blank nên điều hướng bằng Page.navigate.
     */
    private String openTab(String url) throws Exception {
        String tab;
        try (ChromeCdp.Session b = browser().browser()) {
            tab = Json.str(b.send("Target.createTarget", Map.of("url", "about:blank")), "targetId");
        }
        if (tab == null) throw new IOException("Không mở được tab Muse");
        try (ChromeCdp.Session s = page(tab)) {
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

    private Result waitAndDownload(String tab, ChromeCdp.Session first, int seconds, Path target, Consumer<String> say,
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
                if (now - start > 60_000 && now - start < 5 * 60_000 && Boolean.TRUE.equals(s.eval(UNDELIVERED))) {
                    throw new IOException("Muse báo tin nhắn chưa gửi tới máy chủ (Delivery not confirmed) – kiểm tra VPN / mạng của Chrome Muse rồi chạy lại clip");
                }
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                // kết nối DevTools tới tab bị ngắt (tab chuyển tiến trình / Chrome bận) → nối lại đúng tab
                if (++drops > 5) throw new IOException("Mất kết nối tới tab Muse – xem đoạn chat " + threadUrl, e);
                say.accept("Mất kết nối tab Muse, nối lại (" + drops + ")…");
                if (s != first) s.close();
                Thread.sleep(3000);
                s = page(tab);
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
                    return new Result(threadUrl, i[0], (int) i[1], (int) i[2]);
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
