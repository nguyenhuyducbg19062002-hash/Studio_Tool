package ark.service.veo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import ark.entity.VeoAccount;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.Json;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Chrome của từng tài khoản Google (theo profileManager.js của Vidora), mỗi tài khoản một hồ sơ Chrome riêng:
 * <ul>
 * <li><b>Đăng nhập</b>: mở Chrome thường + cổng DevTools; có email / mật khẩu / khoá 2FA thì app tự điền; đăng nhập xong
 * app đọc cookie, lưu, kiểm tra tài khoản rồi đóng Chrome. Hồ sơ đã đăng nhập từ trước → lấy cookie mới ngay.</li>
 * <li><b>Mở Chrome</b>: mở Chrome của tài khoản để dùng bình thường (xem Flow, tự kiểm tra…), app không đọc cookie.</li>
 * </ul>
 */
@Slf4j
@Service
@org.springframework.context.annotation.DependsOn("appChromeCleaner") // huỷ bean này trước AppChromeCleaner (đóng driver rồi mới dọn Chrome)
public class VeoLoginService {
    private static final long TIMEOUT_MS = 10 * 60_000;
    /** Tự lấy cookie ngầm: quá 3 phút không xong (Google đòi xác minh tay…) thì bỏ, báo người dùng bấm Đăng nhập. */
    private static final long AUTO_TIMEOUT_MS = 3 * 60_000;

    private final Path profilesDir;
    private final String flowUrl;
    private final VeoCookieStore cookies;
    private final FlowSessionService sessions;
    private final VeoAccountService accounts;
    private final VeoSettings settings;
    private final Map<Long, Job> jobs = new ConcurrentHashMap<>();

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

    /** Chrome đang mở của một tài khoản: login = đang đăng nhập lấy cookie; ngược lại = Chrome để dùng. */
    final class Job {
        final boolean login;
        volatile boolean auto;
        volatile String state;
        volatile boolean done;
        volatile ChromeCdp chrome;
        final Instant started = Instant.now();

        Job(boolean login, String state) {
            this.login = login;
            this.state = state;
        }
    }

    private Path profile(Long accountId) {
        return profilesDir.resolve(String.valueOf(accountId));
    }

    // ---------- Đăng nhập ----------

    /** Mở Chrome đăng nhập (đang đăng nhập thì thôi; đang mở Chrome để dùng thì đóng rồi mở lại để đọc cookie). */
    public synchronized Map<String, Object> login(Long accountId) {
        accounts.account(accountId);
        Job cur = jobs.get(accountId);
        if (cur != null && !cur.done && cur.login && !cur.auto) return status(accountId);
        if (cur != null && cur.chrome != null) {
            cur.done = true; // đang tự lấy ngầm → thay bằng cửa sổ đăng nhập thấy được
            cur.chrome.close();
        }
        Job j = new Job(true, "Đang mở Chrome…");
        jobs.put(accountId, j);
        Thread t = new Thread(() -> runLogin(accountId, j), "veo-login-" + accountId);
        t.setDaemon(true);
        t.start();
        return status(accountId);
    }

    /** Đang mở Chrome (đăng nhập / tự lấy cookie / dùng) cho tài khoản này. */
    public boolean busy(Long accountId) {
        Job j = jobs.get(accountId);
        return j != null && !j.done;
    }

    /**
     * Tự lấy cookie mới ngầm (Chrome nằm ngoài màn hình): hồ sơ Chrome còn đăng nhập Google thì chỉ cần mở Flow là có
     * cookie mới; không thì tự điền email / mật khẩu / 2FA. Đang có Chrome của tài khoản thì thôi.
     */
    public synchronized boolean autoLogin(Long accountId) {
        if (busy(accountId)) return false;
        Job j = new Job(true, "Đang tự lấy cookie mới (Chrome chạy ngầm)…");
        j.auto = true;
        jobs.put(accountId, j);
        Thread t = new Thread(() -> runLogin(accountId, j), "veo-autologin-" + accountId);
        t.setDaemon(true);
        t.start();
        return true;
    }

    /** Trạng thái Chrome của mọi tài khoản đang / vừa có việc. */
    public Map<Long, Map<String, Object>> statusAll() {
        Map<Long, Map<String, Object>> m = new LinkedHashMap<>();
        for (Long id : jobs.keySet()) m.put(id, status(id));
        return m;
    }

    private void runLogin(Long accountId, Job j) {
        VeoAccount a = accounts.account(accountId);
        Properties secret = cookies.login(accountId);
        String email = a.getEmail() == null ? "" : a.getEmail();
        String password = secret.getProperty("password", "");
        String totp = secret.getProperty("totp", "");
        boolean autofill = !email.isBlank();
        String start = autofill && !cookies.has(accountId)
                ? "https://accounts.google.com/ServiceLogin?continue=" + java.net.URLEncoder.encode(flowUrl + "?pli=1", java.nio.charset.StandardCharsets.UTF_8)
                : flowUrl + "?pli=1";
        AutoFill fill = new AutoFill(email, password, totp);
        try {
            j.chrome = ChromeCdp.launch(profile(accountId), start, settings.proxy(), true, j.auto);
            if (j.auto) j.state = "Đang tự lấy cookie mới (Chrome chạy ngầm)…";
            else j.state = autofill ? "Đang tự đăng nhập " + email + "… (xác minh trên điện thoại / captcha thì làm tay trong Chrome)"
                    : "Đăng nhập Google trong cửa sổ Chrome vừa mở – đăng nhập xong app tự lưu cookie";
            String lastSaved = null;
            long t0 = System.currentTimeMillis();
            long limit = j.auto ? AUTO_TIMEOUT_MS : TIMEOUT_MS;
            while (System.currentTimeMillis() - t0 < limit) {
                if (j.done) return; // đã huỷ
                if (!j.chrome.alive()) {
                    j.state = "Đã đóng Chrome trước khi đăng nhập xong";
                    return;
                }
                List<Map<String, Object>> pages = j.chrome.pages();
                boolean onFlow = false;
                for (Map<String, Object> p : pages) {
                    String url = String.valueOf(p.get("url"));
                    if (url.startsWith(flowUrl.replaceAll("/$", "")) || url.contains("labs.google")) onFlow = true;
                    else if (url.contains("accounts.google.com") && autofill) {
                        String step = fill.step((String) p.get("ws"));
                        if (step != null) j.state = (j.auto ? "Tự lấy cookie: " : "") + step;
                    } else if (url.startsWith("chrome://welcome") || url.startsWith("chrome://newtab")) {
                        navigate((String) p.get("ws"), flowUrl + "?pli=1");
                    }
                }
                String cookie = readCookies(j.chrome);
                if (cookie != null && !cookie.equals(lastSaved) && (onFlow || !autofill)) {
                    lastSaved = cookie;
                    cookies.put(accountId, cookie);
                    sessions.forget(accountId);
                    j.state = "Đã lấy cookie – đang kiểm tra tài khoản trên Flow…";
                    var d = sessions.check(accountId);
                    if (d.status() == VeoAccount.Status.ACTIVE) {
                        j.state = (j.auto ? "Đã tự lấy cookie mới" : "Đăng nhập xong, đã lưu cookie") + " – còn "
                                + (d.credits() == null ? "?" : d.credits()) + " credit";
                        Thread.sleep(1500);
                        return;
                    }
                    j.state = "Có cookie nhưng Flow chưa nhận (" + d.lastError() + ") – tiếp tục chờ đăng nhập";
                } else if (cookie != null && !onFlow && autofill && pages.stream().noneMatch(p -> String.valueOf(p.get("url")).contains("accounts.google.com"))) {
                    for (Map<String, Object> p : pages) navigate((String) p.get("ws"), flowUrl + "?pli=1");
                }
                Thread.sleep(1200);
            }
            if (j.auto) {
                j.state = "Không tự lấy được cookie (Google cần xác minh tay) – bấm Đăng nhập";
                accounts.note(accountId, "Không tự lấy được cookie mới – bấm Đăng nhập để làm tay");
            } else {
                j.state = "Hết 10 phút chờ đăng nhập";
            }
        } catch (Exception e) {
            j.state = "Lỗi: " + GlobalExceptionHandler.describe(e);
            log.warn("Veo login {}: {}", accountId, e.getMessage());
        } finally {
            j.done = true;
            if (j.chrome != null) j.chrome.close(); // như Vidora: lưu xong thì đóng Chrome đăng nhập
            j.chrome = null;
        }
    }

    /** Cookie *.google.com của Chrome (Storage.getCookies mức trình duyệt); null nếu chưa đăng nhập. */
    @SuppressWarnings("unchecked")
    private static String readCookies(ChromeCdp chrome) {
        try (ChromeCdp.Session s = chrome.browser()) {
            Object r = s.send("Storage.getCookies", Map.of());
            Object list = Json.path(r, "cookies");
            return list instanceof List<?> l ? cookieHeader((List<Map<String, Object>>) l) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void navigate(String ws, String url) {
        if (ws == null) return;
        try (ChromeCdp.Session s = ChromeCdp.Session.connect(ws)) {
            s.send("Page.navigate", Map.of("url", url));
        } catch (Exception ignored) {
            // tab vừa đóng
        }
    }

    /** Ghép cookie (danh sách {name, value, domain}) thành header Cookie cho flow.google.com; null nếu chưa đăng nhập. */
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

    /** Tự điền trang đăng nhập Google (theo inspectGoogleLoginTab của Vidora). Mỗi bước không gửi lại trong vài giây. */
    static final class AutoFill {
        final String email, password, totpSecret;
        long lastEmail, lastPassword, lastTotp, lastAction;

        AutoFill(String email, String password, String totpSecret) {
            this.email = email;
            this.password = password;
            this.totpSecret = totpSecret;
        }

        /** Xem trang đăng nhập đang ở bước nào và làm bước đó; trả về mô tả cho giao diện (null = không làm gì). */
        String step(String ws) {
            long now = System.currentTimeMillis();
            if (ws == null || now - lastAction < 1500) return null;
            String totp = Totp.now(totpSecret);
            try (ChromeCdp.Session s = ChromeCdp.Session.connect(ws)) {
                Object r = s.eval(INSPECT.replace("__EMAIL__", Json.write(email)).replace("__HAS_PWD__", String.valueOf(!password.isEmpty()))
                        .replace("__HAS_TOTP__", String.valueOf(totp != null)));
                String step = Json.str(r, "step");
                boolean err = Boolean.TRUE.equals(Json.path(r, "hasError"));
                String errMsg = Json.str(r, "errorMsg");
                if (step == null) return null;
                switch (step) {
                    case "input_email" -> {
                        if (err && lastEmail > 0) return "Google báo: " + errMsg + " – kiểm tra email (Sửa tài khoản) hoặc đăng nhập tay";
                        if (now - lastEmail < 8000) return null;
                        lastEmail = lastAction = now;
                        type(s, "#identifierId, input[name=\"identifier\"], input[type=\"email\"]", email, "#identifierNext button, #identifierNext");
                        return "Đang điền email " + email + "…";
                    }
                    case "input_password" -> {
                        if (err) return "Google báo: " + errMsg + " – kiểm tra mật khẩu (Sửa tài khoản)";
                        if (now - lastPassword < 10000) return null;
                        lastPassword = lastAction = now;
                        type(s, "input[name=\"Passwd\"], input[type=\"password\"], input[name=\"password\"]", password, "#passwordNext button, #passwordNext");
                        return "Đang điền mật khẩu…";
                    }
                    case "input_2fa" -> {
                        if (err && lastTotp > 0 && now - lastTotp < 30000) return "Google báo: " + errMsg + " – kiểm tra khoá 2FA (Sửa tài khoản)";
                        if (now - lastTotp < 10000) return null;
                        lastTotp = lastAction = now;
                        type(s, "#totpPin, input[name=\"totpPin\"], input[id=\"idvPin\"], input[autocomplete=\"one-time-code\"]", totp,
                                "#totpNext button, #totpNext, button[type=\"submit\"]");
                        return "Đang điền mã 2FA…";
                    }
                    case "captcha" -> {
                        lastAction = now;
                        return "Google yêu cầu nhập chữ trong ảnh (captcha) – gõ chữ đó trong cửa sổ Chrome rồi bấm Tiếp, app sẽ làm tiếp";
                    }
                    case "phone_prompt" -> {
                        String n = Json.str(r, "number");
                        return "Google yêu cầu xác minh trên điện thoại" + (n != null && !n.isBlank() ? " – chọn số " + n : "") + " (làm tay)";
                    }
                    case "clicked_totp_option" -> {
                        lastAction = now;
                        return "Chọn xác minh bằng ứng dụng 2FA…";
                    }
                    case "clicked_skip", "clicked_continue", "clicked_account", "clicked_use_another" -> {
                        lastAction = now;
                        return "Đang đăng nhập…";
                    }
                    default -> {
                        return null;
                    }
                }
            } catch (Exception e) {
                return null;
            }
        }

        /** Xoá ô, gõ chữ bằng Input.insertText (như người gõ), Enter, bấm nút Tiếp. */
        private static void type(ChromeCdp.Session s, String selector, String text, String next) throws Exception {
            s.eval("(() => { const e = [...document.querySelectorAll(" + Json.write(selector) + ")].find(x => x.getBoundingClientRect().width > 0 && !x.disabled);"
                    + " if (e) { e.focus(); e.select(); e.value = ''; } })()");
            s.send("Input.insertText", Map.of("text", text));
            Thread.sleep(350);
            s.send("Input.dispatchKeyEvent", Map.of("type", "rawKeyDown", "windowsVirtualKeyCode", 13, "key", "Enter", "code", "Enter", "text", "\r"));
            s.send("Input.dispatchKeyEvent", Map.of("type", "keyUp", "windowsVirtualKeyCode", 13, "key", "Enter", "code", "Enter", "text", "\r"));
            s.eval("document.querySelector(" + Json.write(next) + ")?.click()");
        }

        /** Đoán bước đăng nhập hiện tại; bấm sẵn các nút chọn 2FA / Bỏ qua / Tiếp tục / chọn tài khoản. */
        static final String INSPECT = """
                (() => {
                  const vis = el => { if (!el) return false; const r = el.getBoundingClientRect(), s = getComputedStyle(el);
                    return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0'; };
                  const email = __EMAIL__, hasPwd = __HAS_PWD__, hasTotp = __HAS_TOTP__;
                  const bars = [...document.querySelectorAll('div[role="progressbar"], [aria-busy="true"]')];
                  const anyInput = [...document.querySelectorAll('input')].some(e => vis(e) && !e.disabled && ['email','password','text','tel','number'].includes(e.type));
                  if (bars.some(vis) && !anyInput) return { step: 'busy' };
                  const errEls = [...document.querySelectorAll('[aria-live="assertive"], [jsname="B1Abe"], .o6cuMc, [jsname="h9d3hd"]')];
                  const errEl = errEls.find(e => vis(e) && (e.innerText || '').trim());
                  const errorMsg = errEl ? (errEl.innerText || '').trim() : '';
                  const cap = [...document.querySelectorAll('input[name="ca"], input[name="captcha"], #ca')].find(vis)
                    || ([...document.querySelectorAll('img#captchaimg, img[src*="Captcha"]')].some(vis) ? true : null);
                  if (cap) {
                    const capInput = [...document.querySelectorAll('input[name="ca"], input[name="captcha"], #ca')].find(vis);
                    return { step: 'captcha', typed: !!(capInput && capInput.value) };
                  }
                  const href = location.href, body = (document.body.innerText || '').toLowerCase();
                  const pwd = [...document.querySelectorAll('input[name="Passwd"], input[type="password"], input[name="password"]')].find(vis);
                  if (pwd && hasPwd) return { step: 'input_password', hasError: !!errorMsg, errorMsg };
                  const totp = [...document.querySelectorAll('#totpPin, input[name="totpPin"], input[id="idvPin"], input[autocomplete="one-time-code"]')].find(vis);
                  if (totp && hasTotp) return { step: 'input_2fa', hasError: !!errorMsg, errorMsg };
                  if (/challenge\\/(dp|ipp|iap)/.test(href) || body.includes('check your phone') || body.includes('kiểm tra điện thoại')
                      || body.includes('google sent a notification') || body.includes('google đã gửi thông báo')) {
                    let best = null, size = 0;
                    for (const el of document.querySelectorAll('div, span, strong, h1, h2')) {
                      if (el.children.length) continue; const t = (el.innerText || '').trim();
                      if (!/^\\d{1,3}$/.test(t) || !vis(el)) continue; const fs = parseFloat(getComputedStyle(el).fontSize) || 0;
                      if (fs > size) { size = fs; best = t; } }
                    return { step: 'phone_prompt', number: best || '' };
                  }
                  if (hasTotp && !totp && (href.includes('challenge') || body.includes('xác minh') || body.includes('verify'))) {
                    for (const it of document.querySelectorAll('div[data-challengeindex], li, div[role="link"], div[role="button"]')) {
                      if (!vis(it)) continue; const t = (it.innerText || '').toLowerCase();
                      if (t.includes('authenticator') || t.includes('ứng dụng xác thực') || t.includes('mã từ ứng dụng')) { it.click(); return { step: 'clicked_totp_option' }; } }
                  }
                  const btns = [...document.querySelectorAll('button, a, div[role="button"]')];
                  for (const b of btns) { if (!vis(b)) continue; const t = (b.innerText || '').trim().toLowerCase();
                    if (['không phải bây giờ', 'not now', 'bỏ qua', 'skip', 'để sau'].includes(t)) { b.click(); return { step: 'clicked_skip' }; } }
                  for (const b of btns) { if (!vis(b)) continue; const t = (b.innerText || '').trim().toLowerCase();
                    if (['tiếp tục', 'continue', 'cho phép', 'allow', 'tôi hiểu', 'i understand', 'xác nhận'].includes(t)) { b.click(); return { step: 'clicked_continue' }; } }
                  const items = [...document.querySelectorAll('ul li[data-identifier], div[role="list"] div[data-identifier]')];
                  if (!pwd && !totp && items.length && email) {
                    const m = items.find(it => (it.getAttribute('data-identifier') || '').toLowerCase() === email.toLowerCase()
                      || (it.innerText || '').toLowerCase().includes(email.toLowerCase()));
                    if (m && vis(m)) { m.click(); return { step: 'clicked_account' }; }
                    const other = btns.find(el => { const t = (el.innerText || '').trim().toLowerCase();
                      return (t.includes('sử dụng một tài khoản khác') || t.includes('sử dụng tài khoản khác') || t.includes('use another account')) && vis(el); });
                    if (other) { other.click(); return { step: 'clicked_use_another' }; }
                  }
                  if (!pwd && !totp) {
                    const e = [...document.querySelectorAll('#identifierId, input[name="identifier"], input[type="email"]')].find(vis);
                    if (e && email) return { step: 'input_email', hasError: !!errorMsg, errorMsg };
                  }
                  return { step: 'none' };
                })()
                """;
    }

    // ---------- Mở Chrome để dùng ----------

    /** Mở Chrome của tài khoản tại trang Flow để dùng (không đọc cookie). Đang đăng nhập thì giữ cửa sổ đó. */
    public synchronized Map<String, Object> open(Long accountId) throws Exception {
        accounts.account(accountId);
        Job cur = jobs.get(accountId);
        if (cur != null && !cur.done) {
            if (cur.login) return status(accountId); // cửa sổ đăng nhập đang mở
            if (cur.chrome != null && cur.chrome.alive()) return status(accountId);
        }
        Job j = new Job(false, "Đang mở Chrome…");
        jobs.put(accountId, j);
        j.chrome = ChromeCdp.launch(profile(accountId), flowUrl + "?pli=1", settings.proxy(), false);
        j.state = "Chrome của tài khoản đang mở";
        Thread watch = new Thread(() -> {
            try {
                j.chrome.process().waitFor();
            } catch (InterruptedException ignored) {
                // tắt app
            }
            j.done = true;
            j.state = "Đã đóng Chrome";
        }, "veo-chrome-" + accountId);
        watch.setDaemon(true);
        watch.start();
        return status(accountId);
    }

    public Map<String, Object> status(Long accountId) {
        Job j = jobs.get(accountId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("active", j != null && !j.done);
        m.put("mode", j == null ? null : j.login ? "login" : "open");
        m.put("state", j == null ? null : j.state);
        if (j != null) m.put("started", j.started.toString());
        return m;
    }

    /** Đóng Chrome (đăng nhập hoặc đang mở) của tài khoản. */
    public Map<String, Object> close(Long accountId) {
        Job j = jobs.get(accountId);
        if (j != null && !j.done) {
            j.done = true;
            j.state = j.login ? "Đã huỷ đăng nhập" : "Đã đóng Chrome";
            if (j.chrome != null) j.chrome.close();
        }
        return status(accountId);
    }

    @PreDestroy
    void closeAll() {
        // Tắt app thì đóng cả Chrome "Mở Chrome" người dùng đang xem (09/12/2026: trước đây để lại, sót Chrome sau khi thoát)
        jobs.values().forEach(j -> {
            if (j.chrome != null) j.chrome.close();
        });
    }
}
