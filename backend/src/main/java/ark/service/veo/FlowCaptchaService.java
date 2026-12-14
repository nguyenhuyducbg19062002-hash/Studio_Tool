package ark.service.veo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.openqa.selenium.chrome.ChromeDriver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.Json;
import ark.integration.flow.FlowException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Lấy token reCAPTCHA Enterprise cho Google Flow (bước 4 kế hoạch 2.0, theo seleniumTokenFetcher.js của Vidora):
 * một nhóm Chrome thật mở sẵn trang Flow, mỗi lần gửi tạo video / tải ảnh gọi grecaptcha.enterprise.execute(SITE_KEY, {action}).
 * Token rỗng → xoá dữ liệu trang Flow và tải lại; lỗi lặp lại → tắt mở lại Chrome.
 */
@Slf4j
@Service
@org.springframework.context.annotation.DependsOn("appChromeCleaner") // huỷ bean này trước AppChromeCleaner (đóng driver rồi mới dọn Chrome)
public class FlowCaptchaService {
    public static final String SITE_KEY = "6LdsFiUsAAAAAIjVDZcuLhaHiDn5nnHVXVRQGeMV";
    public static final String ACTION_VIDEO = "VIDEO_GENERATION";
    public static final String ACTION_IMAGE = "IMAGE_GENERATION";

    private final Path chromeDir;
    private final String flowUrl;
    private final VeoSettings settings;
    private final List<Worker> workers = new ArrayList<>();
    private final AtomicInteger next = new AtomicInteger();

    public FlowCaptchaService(@Value("${app.veo-dir:#{systemProperties['user.home']}/.studio-tool/veo}") String veoDir,
                              @Value("${app.flow-base-url:https://flow.google.com}") String flowBaseUrl, VeoSettings settings) {
        this.chromeDir = Path.of(veoDir).resolve("chrome-captcha");
        this.flowUrl = flowBaseUrl.replaceAll("/+$", "") + "/";
        this.settings = settings;
    }

    /** Một Chrome lấy captcha. Mỗi lúc chỉ một luồng dùng (Chrome không chạy song song nhiều execute ổn định). */
    final class Worker {
        final int index;
        ChromeDriver driver;
        String state = "Chưa mở";
        String lastError;
        Instant lastToken;
        int tokens;
        int failures;
        /** Token của Chrome này vừa bị Google chặn "gửi dồn dập" → nghỉ tới lúc này (còn Chrome khác thì dùng Chrome khác). */
        volatile long restUntil;
        /** Lần gần nhất tự mở lại Chrome này vì bị chặn (mỗi Chrome tối đa một lần mỗi AUTO_RESTART_GAP_MS). */
        long lastRestart;

        Worker(int index) {
            this.index = index;
        }

        synchronized void ensureOpen() throws Exception {
            if (driver != null) return;
            state = "Đang mở Chrome…";
            // Ẩn: đặt cửa sổ ngoài màn hình (Chrome vẫn chạy như hiện – không dùng headless vì Google chấm điểm captcha thấp)
            boolean hide = settings.hideCaptcha();
            driver = ChromeLauncher.open(chromeDir.resolve("w" + (index + 1)), settings.proxy(),
                    hide ? -32000 : 40 + index * 60, hide ? -32000 : 40 + index * 40);
            driver.get(flowUrl);
            waitEnterprise(20);
            state = "Sẵn sàng";
            lastError = null;
        }

        void waitEnterprise(int seconds) throws InterruptedException {
            for (int i = 0; i < seconds * 4; i++) {
                Object ok = driver.executeScript("return (typeof window.__flow_real_execute === 'function') || "
                        + "(typeof grecaptcha !== 'undefined' && !!grecaptcha.enterprise && typeof grecaptcha.enterprise.execute === 'function');");
                if (Boolean.TRUE.equals(ok)) return;
                Thread.sleep(250);
            }
            // trang chưa nạp reCAPTCHA: script lấy token tự nạp enterprise.js
        }

        synchronized String token(String action) throws Exception {
            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    ensureOpen();
                    Object r = driver.executeAsyncScript(TOKEN_SCRIPT, SITE_KEY, action);
                    String token = Json.str(r, "token");
                    if (token != null && token.length() > 20) {
                        tokens++;
                        failures = 0;
                        lastToken = Instant.now();
                        state = "Sẵn sàng";
                        lastError = null;
                        return token;
                    }
                    lastError = Json.str(r, "error");
                } catch (Exception e) {
                    lastError = GlobalExceptionHandler.describe(e);
                }
                failures++;
                log.warn("Captcha Chrome #{} lỗi (lần {}): {}", index + 1, attempt, lastError);
                if (attempt == 1) clearAndReload();
                else restart();
            }
            state = "Lỗi";
            throw new FlowException("RECAPTCHA_TOKEN_EMPTY", 0, "Không lấy được captcha " + action + ": " + lastError);
        }

        void clearAndReload() {
            try {
                state = "Xoá dữ liệu Flow & tải lại…";
                driver.executeCdpCommand("Storage.clearDataForOrigin", Map.of("origin", flowUrl.replaceAll("/$", ""), "storageTypes", "all"));
                driver.get(flowUrl);
                waitEnterprise(20);
            } catch (Exception e) {
                restart();
            }
        }

        synchronized void restart() {
            state = "Mở lại Chrome…";
            ChromeLauncher.quietQuit(driver);
            driver = null;
        }

        synchronized void close() {
            ChromeLauncher.quietQuit(driver);
            driver = null;
            state = "Đã tắt";
        }
    }

    /** Chrome đã cấp token gần nhất cho luồng này (submit lấy token rồi gửi trên cùng luồng) – để biết Chrome nào bị chặn. */
    private final ThreadLocal<Worker> lastWorker = new ThreadLocal<>();

    /** Chrome bị chặn nghỉ bao lâu trước khi được chia lượt lại (khi còn Chrome khác). */
    static final long WORKER_REST_MS = 60_000;

    /** Lấy token (tự mở Chrome nếu chưa mở). Nhiều Chrome thì chia lượt lần lượt, bỏ qua Chrome đang nghỉ vì bị chặn. */
    public String token(String action) throws Exception {
        Worker w;
        synchronized (workers) {
            int n = Math.max(1, settings.captchaBrowsers());
            while (workers.size() < n) workers.add(new Worker(workers.size()));
            while (workers.size() > n) workers.remove(workers.size() - 1).close();
            w = pick(workers, next.getAndIncrement(), System.currentTimeMillis());
        }
        lastWorker.set(w);
        return w.token(action);
    }

    /** Chrome thứ start (vòng tròn), bỏ qua Chrome đang nghỉ; tất cả đang nghỉ → Chrome hết nghỉ sớm nhất. */
    static Worker pick(List<Worker> ws, int start, long now) {
        Worker soonest = null;
        for (int i = 0; i < ws.size(); i++) {
            Worker w = ws.get(Math.floorMod(start + i, ws.size()));
            if (w.restUntil <= now) return w;
            if (soonest == null || w.restUntil < soonest.restUntil) soonest = w;
        }
        return soonest;
    }

    /**
     * Google báo UNUSUAL_ACTIVITY cho lần gửi vừa rồi của luồng này: chỉ làm mới đúng Chrome đã cấp token (mở lại, dữ liệu trang
     * mới) và cho nó nghỉ – các lần gửi sau lấy token ở Chrome khác. Trước đây tắt hết mọi Chrome, các luồng đang lấy captcha
     * ở Chrome khác cũng hỏng theo.
     */
    public void refusedLast() {
        Worker w = lastWorker.get();
        if (w == null) {
            restartAllDebounced();
            return;
        }
        long now = System.currentTimeMillis();
        boolean others;
        synchronized (workers) {
            others = workers.stream().anyMatch(o -> o != w && o.restUntil <= now);
        }
        if (others) w.restUntil = now + WORKER_REST_MS; // chỉ một Chrome thì không cho nghỉ (không có Chrome nào khác để dùng)
        synchronized (w) {
            if (now - w.lastRestart < AUTO_RESTART_GAP_MS) return;
            w.lastRestart = now;
        }
        log.warn("Google Flow báo UNUSUAL_ACTIVITY – làm mới Chrome captcha #{}{}", w.index + 1, others ? ", tạm dùng Chrome khác" : "");
        w.restart();
    }

    /** Mở sẵn Chrome (nút "Mở Chrome captcha"). */
    public void warmUp() throws Exception {
        token(ACTION_VIDEO);
    }

    /** Đưa các cửa sổ Chrome captcha ra giữa màn hình (xem trang Flow / kiểm tra lỗi). */
    public void showAll() {
        synchronized (workers) {
            for (Worker w : workers) {
                if (w.driver == null) continue;
                try {
                    w.driver.manage().window().setPosition(new org.openqa.selenium.Point(60 + w.index * 60, 60 + w.index * 40));
                } catch (Exception ignored) {
                    // Chrome vừa đóng
                }
            }
        }
    }

    /** Đưa các cửa sổ Chrome captcha ra ngoài màn hình. */
    public void hideAll() {
        synchronized (workers) {
            for (Worker w : workers) {
                if (w.driver == null) continue;
                try {
                    w.driver.manage().window().setPosition(new org.openqa.selenium.Point(-32000, -32000));
                } catch (Exception ignored) {
                    // Chrome vừa đóng
                }
            }
        }
    }

    public void restartAll() {
        synchronized (workers) {
            workers.forEach(Worker::restart);
            lastRestart = System.currentTimeMillis();
        }
    }

    /** Khoảng tối thiểu giữa hai lần tự mở lại Chrome captcha khi Google báo gửi dồn dập. */
    static final long AUTO_RESTART_GAP_MS = 60_000;
    private long lastRestart;

    /**
     * Mở lại Chrome captcha khi Google báo UNUSUAL_ACTIVITY – tối đa một lần mỗi phút. Trước đây mỗi luồng bị chặn đều tắt hết
     * Chrome, 20 luồng cùng lỗi thì Chrome bị tắt 20 lần, các luồng đang lấy captcha cũng hỏng theo.
     */
    public void restartAllDebounced() {
        synchronized (workers) {
            if (System.currentTimeMillis() - lastRestart < AUTO_RESTART_GAP_MS) return;
            log.warn("Google Flow báo UNUSUAL_ACTIVITY – làm mới Chrome captcha");
            restartAll();
        }
    }

    public List<Map<String, Object>> status() {
        List<Map<String, Object>> out = new ArrayList<>();
        synchronized (workers) {
            for (Worker w : workers) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("index", w.index + 1);
                m.put("state", w.state);
                m.put("open", w.driver != null);
                m.put("tokens", w.tokens);
                m.put("failures", w.failures);
                if (w.restUntil > System.currentTimeMillis()) m.put("restUntil", Instant.ofEpochMilli(w.restUntil).toString());
                if (w.lastToken != null) m.put("lastToken", w.lastToken.toString());
                if (w.lastError != null) m.put("lastError", w.lastError);
                out.add(m);
            }
        }
        return out;
    }

    @PreDestroy
    public void closeAll() {
        synchronized (workers) {
            workers.forEach(Worker::close);
            workers.clear();
        }
    }

    /**
     * executeAsyncScript(script, siteKey, action): dùng hàm execute thật của trang; chưa có thì tự nạp enterprise.js.
     * Trả về {token, error}. (Theo _fetchBatch của Vidora, một action mỗi lần.)
     */
    static final String TOKEN_SCRIPT = """
            const done = arguments[arguments.length - 1];
            const SITE_KEY = arguments[0], action = arguments[1];
            let finished = false;
            const finish = v => { if (!finished) { finished = true; done(v); } };
            const has = () => (typeof window.__flow_real_execute === 'function') ||
              (typeof grecaptcha !== 'undefined' && grecaptcha.enterprise && typeof grecaptcha.enterprise.execute === 'function');
            const load = () => new Promise((resolve, reject) => {
              if (has()) return resolve();
              let url = 'https://www.google.com/recaptcha/enterprise.js?trustedtypes=true&render=' + encodeURIComponent(SITE_KEY) + '&st=' + Date.now();
              try {
                if (window.trustedTypes) {
                  let p; try { p = trustedTypes.createPolicy('st-captcha-' + Date.now(), { createScriptURL: u => u }); } catch (e) { p = trustedTypes.defaultPolicy; }
                  if (p && p.createScriptURL) url = p.createScriptURL(url);
                }
              } catch (e) {}
              const tag = document.createElement('script');
              const nonce = document.querySelector('script[nonce]');
              if (nonce && nonce.nonce) tag.nonce = nonce.nonce;
              tag.src = url; tag.onload = () => resolve(); tag.onerror = () => reject(new Error('Không tải được enterprise.js'));
              document.head.appendChild(tag);
            });
            const wait = () => new Promise(resolve => {
              const t0 = Date.now();
              (function check() {
                if (has()) return resolve(true);
                if (Date.now() - t0 > 10000) return resolve(false);
                setTimeout(check, 100);
              })();
            });
            setTimeout(() => finish({ token: null, error: 'Timeout chờ grecaptcha.enterprise.execute' }), 25000);
            load().then(wait).then(ok => {
              if (!ok) return finish({ token: null, error: 'Trang không có grecaptcha.enterprise' });
              const fn = window.__flow_real_execute || grecaptcha.enterprise.execute.bind(grecaptcha.enterprise);
              const go = () => Promise.resolve(fn(SITE_KEY, { action }))
                .then(token => finish({ token: typeof token === 'string' ? token : null, error: null }))
                .catch(e => finish({ token: null, error: String((e && e.message) || e) }));
              if (window.grecaptcha && grecaptcha.enterprise && grecaptcha.enterprise.ready) grecaptcha.enterprise.ready(go); else go();
            }).catch(e => finish({ token: null, error: String((e && e.message) || e) }));
            """;
}
