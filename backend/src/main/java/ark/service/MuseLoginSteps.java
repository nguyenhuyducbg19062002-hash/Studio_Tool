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
 * Đăng nhập Muse: nhập mã OTP, gõ / bấm trên trang, đọc JSON qua tab Chrome, cookie, kiểm IP ra.
 * Tách từ MuseService.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class MuseLoginSteps {
    private final MuseService sr;

    MuseLoginSteps(MuseService sr) {
        this.sr = sr;
    }

    /** Một lượt đăng nhập OTP; ném {@link SessionExpired} nếu Muse đòi tải lại. */
    boolean otpAttempt(String acct, ChromeCdp.Session s, String email, ark.service.muse.OtpMailbox inbox) throws Exception {
        if (waitEval(s, "!!document.querySelector('textarea')", 8_000)) return true; // đã đăng nhập sẵn
        if (Boolean.TRUE.equals(s.eval(MuseService.EXPIRED_JS))) throw new MuseService.SessionExpired();
        if (!waitEval(s, "!!document.querySelector('input')", 40_000)) throw new IOException("Trang đăng nhập Muse không hiện ô email");
        // mail đã có TRƯỚC khi gửi email (mã cũ) – chụp trước khi bấm Continue: mail mã mới tới rất nhanh, chụp sau thì mã mới
        // bị coi là cũ và chờ hết 150s (21/12/2026: 2/10 tài khoản)
        java.util.Set<String> before = inbox.snapshot();
        // 1) nhập email rồi Continue
        s.eval("(() => { const i = document.querySelector('input[aria-label=\"Mobile number or email\"]') || document.querySelector('input[type=text]'); if (i) i.focus(); })()");
        type(s, email);
        Thread.sleep(600);
        clickByText(s, "continue");
        // 2) chờ ô nhập mã (hoặc báo hết phiên)
        String codeSel = "document.querySelector('input[aria-label=\"6-digit security code\"]') || [...document.querySelectorAll('input')].find(x => x.type !== 'checkbox' && x !== document.querySelector('input[aria-label=\"Mobile number or email\"]'))";
        long codeEnd = System.currentTimeMillis() + 40_000L;
        while (!Boolean.TRUE.equals(s.eval("!!(" + codeSel + ")"))) {
            if (Boolean.TRUE.equals(s.eval(MuseService.EXPIRED_JS))) throw new MuseService.SessionExpired();
            if (System.currentTimeMillis() > codeEnd) throw new IOException("Muse không chuyển sang bước nhập mã – email có thể sai hoặc bị chặn");
            Thread.sleep(800);
        }
        // 3) đọc mã OTP mới từ hộp thư
        String code = null;
        long end = System.currentTimeMillis() + 150_000L;
        while (System.currentTimeMillis() < end) {
            code = inbox.newCode(before);
            if (code != null) break;
            if (Boolean.TRUE.equals(s.eval(MuseService.EXPIRED_JS))) throw new MuseService.SessionExpired();
            Thread.sleep(3000);
        }
        if (code == null) {
            String why = inbox.lastError();
            throw new IOException("Không nhận được mã sau 150s (" + inbox.describe() + ")" + (why != null ? ": " + why : ""));
        }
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
            if (Boolean.TRUE.equals(s.eval(MuseService.EXPIRED_JS))) throw new MuseService.SessionExpired();
            Thread.sleep(1000);
        }
        return false;
    }
    /** Gõ chữ bằng phím thật (khung đăng nhập nhận value qua sự kiện bàn phím). */
    static void type(ChromeCdp.Session s, String text) throws Exception {
        s.send("Input.insertText", Map.of("text", text));
    }
    /** Bấm nút / link có nội dung đúng {@code text} (không phân biệt hoa thường). */
    static void clickByText(ChromeCdp.Session s, String text) throws Exception {
        s.eval("[...document.querySelectorAll('button,a')].find(b => b.textContent.trim().toLowerCase() === " + Json.write(text)
                + " && b.offsetParent)?.click()");
    }
    static boolean waitEval(ChromeCdp.Session s, String js, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (Boolean.TRUE.equals(s.eval("!!(" + js + ")"))) return true;
            Thread.sleep(800);
        }
        return false;
    }
    /** Đọc một trang JSON bằng Chrome của tài khoản (Chrome đi qua VPN / proxy, phân giải tên miền phía máy chủ VPN). */
    Object readJsonInChrome(String acct, String url) throws Exception {
        String tab = sr.pageSteps.openTab(acct, url);
        try (ChromeCdp.Session s = sr.pageSteps.page(acct, tab)) {
            for (int i = 0; i < 20; i++) {
                Object t = s.eval("document.readyState === 'complete' && document.body ? document.body.innerText : null");
                if (t instanceof String str && str.indexOf('{') >= 0 && str.lastIndexOf('}') > str.indexOf('{')) {
                    return Json.parse(str.substring(str.indexOf('{'), str.lastIndexOf('}') + 1));
                }
                Thread.sleep(500);
            }
            throw new IOException("Không đọc được hộp thư qua Chrome");
        } finally {
            sr.pageSteps.closeTarget(acct, tab);
        }
    }
    /** Tải lại các tab muse.ai khác của hồ sơ (trừ tab {@code except}) để chúng nhận cookie vừa chèn. */
    void reloadMuseTabs(String acct, String except) {
        try {
            for (Map<String, Object> p : sr.browser(acct).pages()) {
                if (except != null && except.equals(p.get("id"))) continue;
                if (!String.valueOf(p.get("url")).startsWith(MuseService.HOME)) continue;
                try (ChromeCdp.Session s = ChromeCdp.Session.connect(String.valueOf(p.get("ws")))) {
                    s.send("Page.navigate", Map.of("url", MuseService.HOME), 15);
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
            ck.put("url", MuseService.HOME);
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
    /** Quốc gia IP hiện tại của hồ sơ (qua extension) đọc từ một session bất kỳ của hồ sơ đó. */
    static boolean egressIs(ChromeCdp.Session s, String want) {
        try {
            Object c = s.evalStrict("fetch('https://ipinfo.io/json', {cache: 'no-store'}).then(r => r.json()).then(j => j.country || '').catch(() => '')", 20);
            return want.equalsIgnoreCase(String.valueOf(c));
        } catch (Exception e) {
            return false;
        }
    }
}
