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
 * Các bước trên trang muse.ai qua CDP: mở tab, gắn ảnh, gửi prompt, chờ video, mở trình xem, tải video.
 * Tách từ MuseService.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class MusePage {
    private final MuseService sr;

    MusePage(MuseService sr) {
        this.sr = sr;
    }

    ChromeCdp.Session page(String acct, String targetId) throws Exception {
        for (int i = 0; i < 50; i++) {
            for (Map<String, Object> p : sr.browser(acct).pages()) {
                if (targetId.equals(p.get("id"))) return ChromeCdp.Session.connect(String.valueOf(p.get("ws")));
            }
            Thread.sleep(200);
        }
        throw new IOException("Không kết nối được tab Muse");
    }
    void closeTarget(String acct, String targetId) {
        if (targetId == null || acct == null) return;
        try (ChromeCdp.Session b = sr.browser(acct).browser()) {
            b.send("Target.closeTarget", Map.of("targetId", targetId));
        } catch (Exception e) {
            log.debug("Không đóng được tab Muse: {}", e.toString());
        }
    }
    /**
     * Mở tab hiển thị rồi điều hướng tới {@code url}. Tab nền bị Chrome giảm tốc / không dựng trang (Muse báo "Delivery not
     * confirmed", ô nhắn tin không hiện); tạo tab thẳng với url đôi khi kẹt ở about:blank nên điều hướng bằng Page.navigate.
     */
    String openTab(String acct, String url) throws Exception {
        String tab;
        try (ChromeCdp.Session b = sr.browser(acct).browser()) {
            tab = Json.str(b.send("Target.createTarget", Map.of("url", "about:blank")), "targetId");
        }
        if (tab == null) throw new IOException("Không mở được tab Muse");
        try (ChromeCdp.Session s = page(acct, tab)) {
            keepActive(s);
            s.send("Page.navigate", Map.of("url", url), 30);
        }
        return tab;
    }
    /** Thu nhỏ ảnh tham chiếu về JPEG cạnh dài ≤1600px vào thư mục tạm (giữ thứ tự, tên theo mã ảnh). */
    static List<Path> shrink(List<Path> images, Consumer<String> say) throws IOException {
        Path dir = Files.createTempDirectory("muse-refs-");
        List<Path> out = new ArrayList<>();
        long before = 0, after = 0;
        for (Path p : images) {
            before += Files.size(p);
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(p.toFile());
            if (src == null) throw new IOException("Không đọc được ảnh " + p.getFileName());
            double k = Math.min(1.0, (double) MuseService.MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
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
    static void waitDelivered(ChromeCdp.Session s, Consumer<String> say) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 10 * 60_000L) {
            Thread.sleep(3000);
            Object sending = s.eval("/still sending|sending…|đang gửi/i.test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))");
            if (!Boolean.TRUE.equals(sending)) return;
            if (Boolean.TRUE.equals(s.eval(MuseService.UNDELIVERED))) break;
            say.accept("Muse đang nhận tin nhắn + ảnh (" + (System.currentTimeMillis() - start) / 1000 + "s)…");
        }
        throw new IOException("Muse chưa nhận được tin nhắn (vẫn \"Still sending\" / Delivery not confirmed) – VPN / mạng của Chrome Muse quá chậm, thử server VPN khác rồi chạy lại");
    }
    /** Báo trang luôn được xem / đang focus để Chrome không giảm tốc hay đóng băng tab Muse khi cửa sổ bị che. */
    static void keepActive(ChromeCdp.Session s) {
        try {
            s.send("Emulation.setFocusEmulationEnabled", Map.of("enabled", true));
            s.send("Page.enable", Map.of());
            s.send("Page.setWebLifecycleState", Map.of("state", "active"));
        } catch (Exception e) {
            log.debug("keepActive: {}", e.toString());
        }
    }
    /** Chờ ô nhắn tin hiện ra; null nếu hết giờ (thường là chưa đăng nhập). */
    static Object waitComposer(ChromeCdp.Session s, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Object ok = s.eval("!!(" + MuseService.COMPOSER + ")");
            if (Boolean.TRUE.equals(ok)) return Boolean.TRUE;
            Thread.sleep(1000);
        }
        return null;
    }
    /** Gắn ảnh vào ô file của khung chat (CDP DOM.setFileInputFiles – không giới hạn dung lượng như kéo thả). */
    static void attach(ChromeCdp.Session s, List<Path> images, Consumer<String> say) throws Exception {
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
    static void send(ChromeCdp.Session s, String text) throws Exception {
        s.eval("(" + MuseService.COMPOSER + ")?.focus()");
        s.send("Input.insertText", Map.of("text", text), 30);
        Thread.sleep(800);
        key(s, "Enter", 13);
        for (int i = 0; i < 10; i++) {
            Thread.sleep(1000);
            Object left = s.eval("((" + MuseService.COMPOSER + ")?.value || '').length");
            if (left instanceof Number n && n.intValue() == 0) return;
            if (i == 4) {
                s.eval("[...document.querySelectorAll('button')].find(b => /gửi|send/i.test(b.getAttribute('aria-label') || '') && !b.disabled)?.click()");
            }
        }
        throw new IOException("Muse chưa nhận tin nhắn (ô nhắn tin vẫn còn chữ) – có thể ảnh chưa tải xong hoặc prompt quá dài");
    }
    static void key(ChromeCdp.Session s, String key, int code) throws Exception {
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
    MuseService.Result waitAndDownload(String acct, String tab, ChromeCdp.Session first, int seconds, Path target, Consumer<String> say,
                                   BooleanSupplier cancelled, String threadUrl) throws Exception {
        return waitAndDownload(acct, tab, first, seconds, target, say, cancelled, threadUrl, null);
    }

    /** made: đặt true khi Muse đã làm ra video (đã tốn lượt) – kể cả khi tải về lỗi sau đó. */
    MuseService.Result waitAndDownload(String acct, String tab, ChromeCdp.Session first, int seconds, Path target, Consumer<String> say,
                                   BooleanSupplier cancelled, String threadUrl, java.util.concurrent.atomic.AtomicBoolean made) throws Exception {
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
                names = s.eval(MuseService.VIDEO_NAMES);
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(MuseService.REGION_BLOCKED_JS))) throw new MuseService.RegionBlocked();
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(MuseService.QUOTA_JS))) throw new MuseService.QuotaReached();
                if (seen.isEmpty() && Boolean.TRUE.equals(s.eval(MuseService.EXPIRED_JS))) throw new IOException(
                        "Muse báo phiên đăng nhập hết hạn khi tạo video – đăng nhập lại tài khoản này (cookie mới hoặc đăng nhập OTP) rồi chạy lại. Đoạn chat: " + threadUrl);
                if (now - start > 60_000 && now - start < 5 * 60_000 && Boolean.TRUE.equals(s.eval(MuseService.UNDELIVERED))) {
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
                    if (made != null) made.set(true);
                    say.accept("Muse đã gửi " + name + " (" + Math.round(info[0]) + "s, " + (int) info[1] + "×" + (int) info[2] + ")");
                }
            }
            // Mở lại đoạn chat: Muse hiện video thành trình phát ngay trong trang (không có nút tên .mp4) → lấy theo src
            if (s.eval(MuseService.INLINE_VIDEOS) instanceof List<?> inl) {
                for (Object o : inl) {
                    if (!(o instanceof List<?> v) || v.size() != 4) continue;
                    String key = "src:" + v.get(0);
                    if (seen.containsKey(key)) continue;
                    double[] info = {((Number) v.get(1)).doubleValue(), ((Number) v.get(2)).doubleValue(), ((Number) v.get(3)).doubleValue()};
                    seen.put(key, info);
                    if (firstVideoAt == 0) firstVideoAt = now;
                    if (made != null) made.set(true);
                    say.accept("Thấy video Muse trong trang (" + Math.round(info[0]) + "s, " + (int) info[1] + "×" + (int) info[2] + ")");
                }
            }
            String best = longest(seen);
            if (best != null) {
                double got = seen.get(best)[0];
                boolean full = got >= seconds - 3;
                if (full || now - firstVideoAt > MuseService.DRAFT_GRACE_MS || now - start > MuseService.MAX_WAIT_MS) {
                    say.accept("Đang tải " + best + " từ Muse…");
                    download(s, best, target);
                    double[] i = seen.get(best);
                    return new MuseService.Result(acct, threadUrl, i[0], (int) i[1], (int) i[2]);
                }
                say.accept("Muse gửi bản ngắn " + Math.round(got) + "s, chờ bản " + seconds + "s…");
            } else {
                if (now - start > MuseService.MAX_WAIT_MS) throw new IOException("Muse không trả video sau " + MuseService.MAX_WAIT_MS / 60_000 + " phút – xem đoạn chat " + threadUrl);
                if (!nudged && now - start > MuseService.NUDGE_AFTER_MS && !busy(s)) {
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
    static boolean busy(ChromeCdp.Session s) throws Exception {
        Object r = s.eval("/tạo video|tạo nhạc|đang làm|generating|creating/i.test((document.querySelector('[role=log]') || document.body).innerText.slice(-2500))");
        return Boolean.TRUE.equals(r);
    }
    static String longest(Map<String, double[]> seen) {
        String best = null;
        for (var e : seen.entrySet()) if (best == null || e.getValue()[0] > seen.get(best)[0]) best = e.getKey();
        return best;
    }
    /** JS mở trình xem video theo tên file. */
    static String openViewer(String name) {
        // nút đang hiện trước; không có thì nút nào cũng được (cuộn tới rồi bấm)
        return "(() => { const all = [...document.querySelectorAll('[aria-label*=' + JSON.stringify(" + Json.write(name) + ") + ']')];"
                + " const b = all.find(x => x.offsetParent) || all[0]; if (!b) return false; b.scrollIntoView({block: 'center'}); b.click();"
                + " return true; })()";
    }
    /** Mở trình xem video, thử lại vài lần (ngay sau khi đóng trình xem, nút video có thể chưa bấm được). */
    static boolean openViewerRetry(ChromeCdp.Session s, String name) throws Exception {
        for (int i = 0; i < 10; i++) {
            Object big = s.eval("(() => { const v = " + MuseService.BIG_VIDEO + "; return !!(v && v.videoWidth >= 640) })()");
            if (Boolean.TRUE.equals(big)) return true; // trình xem đang mở sẵn
            if (Boolean.TRUE.equals(s.eval(openViewer(name)))) return true;
            Thread.sleep(1000);
        }
        return false;
    }
    /** Mở trình xem để đọc thời lượng / kích thước video; null nếu chưa đọc được. */
    static double[] probe(ChromeCdp.Session s, String name) throws Exception {
        if (!Boolean.TRUE.equals(s.eval(openViewer(name)))) return null;
        try {
            for (int i = 0; i < 20; i++) {
                Thread.sleep(500);
                Object r = s.eval("(() => { const v = " + MuseService.BIG_VIDEO + "; return v && v.videoWidth >= 640 && isFinite(v.duration)"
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
    static void download(ChromeCdp.Session s, String name, Path target) throws Exception {
        boolean inline = name.startsWith("src:"); // video phát ngay trong trang: tải thẳng theo src, không mở trình xem
        if (!inline && !openViewerRetry(s, name)) throw new IOException("Không mở được video " + name + " trên Muse");
        try {
            Object size = null;
            for (int i = 0; i < 40 && !(size instanceof Number); i++) {
                Thread.sleep(500);
                String src = inline ? Json.write(name.substring(4)) : "(() => { const v = " + MuseService.BIG_VIDEO + "; return v && v.videoWidth >= 640 ? (v.currentSrc || v.src) : null })()";
                size = s.evalStrict("(async () => { const src = " + src + "; if (!src) return null;"
                        + " window.__museBlob = await fetch(src).then(r => r.blob()); return window.__museBlob.size })()", 120);
            }
            if (!(size instanceof Number n) || n.longValue() == 0) throw new IOException("Không đọc được file video " + name + " trên Muse");
            long total = n.longValue();
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".part");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                for (long off = 0; off < total; off += MuseService.CHUNK) {
                    long end = Math.min(total, off + MuseService.CHUNK);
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
    static void sleepUnlessCancelled(long ms, BooleanSupplier cancelled) throws InterruptedException {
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
}
