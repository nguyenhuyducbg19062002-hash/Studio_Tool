package ark.service.veo;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import ark.config.Config;
import lombok.RequiredArgsConstructor;

/**
 * Cài đặt Veo (lưu trong config.properties của Studio Tool): số Chrome captcha, số clip song song mỗi tài khoản, proxy.
 */
@Component
@RequiredArgsConstructor
public class VeoSettings {
    private final Config config;

    /** Số Chrome lấy captcha (1–5). */
    public int captchaBrowsers() {
        return clamp(config.getInt("veo_captcha_browsers", 1), 1, MAX_CAPTCHA_BROWSERS);
    }

    /**
     * Trần mỗi tài khoản Google: 20 video, 40 ảnh gửi / chạy cùng lúc (bản 2.1.9; 2.1.7–2.1.8: 10 / 30; trước đó 999, để cao dễ bị Google báo "gửi dồn dập").
     * Số đã lưu cao hơn bị hạ về trần.
     */
    public static final int MAX_VIDEO_THREADS = 20;
    public static final int MAX_IMAGE_THREADS = 40;
    /** Trần cả app (mỗi loại video / ảnh): {@value} luồng, chia cho các tài khoản – nhiều tài khoản cũng không vượt. */
    public static final int MAX_TOTAL_THREADS = 50;
    /** Mỗi Chrome captcha tốn RAM nên giữ trần 20. */
    public static final int MAX_CAPTCHA_BROWSERS = 20;
    /** Mặc định bằng trần: 20 video, 40 ảnh mỗi tài khoản. Tốc độ gửi thật do FlowRpcGate giãn cách. */
    public static final int DEFAULT_VIDEO_THREADS = MAX_VIDEO_THREADS;
    public static final int DEFAULT_IMAGE_THREADS = MAX_IMAGE_THREADS;

    /** Số video Veo chạy cùng lúc trên một tài khoản Google (1–10, mặc định 10). */
    public int threadsPerAccount() {
        return clamp(config.getInt("veo_threads_per_account", DEFAULT_VIDEO_THREADS), 1, MAX_VIDEO_THREADS);
    }

    /** Số ảnh tạo cùng lúc trên một tài khoản Google (1–30, mặc định 30). */
    public int imageThreadsPerAccount() {
        return clamp(config.getInt("veo_image_threads_per_account", DEFAULT_IMAGE_THREADS), 1, MAX_IMAGE_THREADS);
    }

    /** true (mặc định) = Chrome lấy captcha mở ở ngoài màn hình (vẫn chạy thật, không hiện lên làm phiền). */
    public boolean hideCaptcha() {
        return !"false".equalsIgnoreCase(config.getString("veo_hide_captcha", "true"));
    }

    /** Proxy "host:port" hoặc "host:port:user:pass" cho mọi request Flow + Chrome; trống = không dùng. */
    public String proxyRaw() {
        return config.getString("veo_proxy", "");
    }

    /** host:port của proxy (Chrome không nhận user:pass trên dòng lệnh). */
    /** Cứ bao nhiêu phút tự làm mới cookie + credit mỗi tài khoản (0 = tắt). Mặc định 3. */
    public int autoRefreshMinutes() {
        return clamp(config.getInt("veo_auto_refresh_minutes", 3), 0, 120);
    }

    public String proxy() {
        String[] p = proxyRaw().split(":");
        return p.length >= 2 ? p[0].trim() + ":" + p[1].trim() : null;
    }

    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("captchaBrowsers", captchaBrowsers());
        m.put("autoRefreshMinutes", autoRefreshMinutes());
        m.put("threadsPerAccount", threadsPerAccount());
        m.put("imageThreadsPerAccount", imageThreadsPerAccount());
        m.put("maxVideoThreads", MAX_VIDEO_THREADS);
        m.put("maxImageThreads", MAX_IMAGE_THREADS);
        m.put("maxTotalThreads", MAX_TOTAL_THREADS);
        m.put("maxCaptchaBrowsers", MAX_CAPTCHA_BROWSERS);
        m.put("proxy", proxyRaw());
        m.put("hideCaptcha", hideCaptcha());
        return m;
    }

    public Map<String, Object> save(Map<String, Object> body) throws IOException {
        if (body.get("autoRefreshMinutes") != null) {
            config.setString("veo_auto_refresh_minutes", String.valueOf(clamp(num(body.get("autoRefreshMinutes")), 0, 120)));
        }
        if (body.get("captchaBrowsers") != null) config.setString("veo_captcha_browsers", String.valueOf(clamp(num(body.get("captchaBrowsers")), 1, MAX_CAPTCHA_BROWSERS)));
        if (body.get("threadsPerAccount") != null) {
            config.setString("veo_threads_per_account", String.valueOf(clamp(num(body.get("threadsPerAccount")), 1, MAX_VIDEO_THREADS)));
        }
        if (body.get("imageThreadsPerAccount") != null) {
            config.setString("veo_image_threads_per_account", String.valueOf(clamp(num(body.get("imageThreadsPerAccount")), 1, MAX_IMAGE_THREADS)));
        }
        if (body.get("hideCaptcha") != null) config.setString("veo_hide_captcha", String.valueOf(Boolean.parseBoolean(String.valueOf(body.get("hideCaptcha")))));
        if (body.get("proxy") != null) {
            String p = String.valueOf(body.get("proxy")).trim();
            if (!p.isEmpty() && !p.matches("[^:\\s]+:\\d{2,5}(:[^:]*:[^:]*)?")) {
                throw new IllegalArgumentException("Proxy phải có dạng host:port hoặc host:port:user:pass");
            }
            config.setString("veo_proxy", p);
        }
        config.save();
        return view();
    }

    private static int num(Object o) {
        try {
            return (int) Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Giá trị không phải số: " + o);
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
