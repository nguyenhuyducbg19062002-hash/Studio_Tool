package ark.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.springframework.stereotype.Component;

/**
 * Settings stored in %USERPROFILE%\.studio-tool\config.properties (outside the project,
 * so the API key never ends up in source control). ARK_API_KEY env var is used as fallback.
 */
@Component
public class Config {
    public static final String DEFAULT_BASE_URL = "https://ark.ap-southeast.bytepluses.com/api/v3";

    private final Path file;
    private final Properties props = new Properties();

    public Config() {
        file = Path.of(System.getProperty("user.home"), ".studio-tool", "config.properties");
        // Lần đầu chạy Studio Tool: lấy sẵn key BytePlus / BOTSD / 888API đã nhập ở Ark Studio (chép, không dùng chung file)
        Path ark = Path.of(System.getProperty("user.home"), ".byteplus-ark", "config.properties");
        if (!Files.exists(file) && Files.exists(ark)) {
            try {
                Files.createDirectories(file.getParent());
                Files.copy(ark, file);
            } catch (IOException e) {
                System.err.println("Khong chep duoc cau hinh Ark Studio: " + e.getMessage());
            }
        }
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                props.load(r);
            } catch (IOException e) {
                System.err.println("Khong doc duoc config: " + e.getMessage());
            }
        }
    }

    public void save() throws IOException {
        java.io.StringWriter w = new java.io.StringWriter();
        props.store(w, "BytePlus ModelArk settings");
        if (Files.isRegularFile(file) && !SafeFiles.zeroFilled(file)) SafeFiles.dailySnapshot(file, 7);
        SafeFiles.writeDurable(file, w.toString()); // trước đây ghi đè thẳng: máy tắt ngang giữa chừng là mất hết API key
    }

    public Path file() { return file; }

    public String apiKey() {
        String k = props.getProperty("api_key", "").trim();
        if (k.isEmpty()) {
            String env = System.getenv("ARK_API_KEY");
            if (env != null) k = env.trim();
        }
        return k;
    }

    public String storedApiKey() { return props.getProperty("api_key", ""); }

    public void setApiKey(String key) { props.setProperty("api_key", key == null ? "" : key.trim()); }

    public String baseUrl() {
        String u = props.getProperty("base_url", "").trim();
        return u.isEmpty() ? DEFAULT_BASE_URL : u;
    }

    public void setBaseUrl(String url) { props.setProperty("base_url", url == null ? "" : url.trim()); }

    public Path outputDir() {
        String d = props.getProperty("output_dir", "").trim();
        if (!d.isEmpty()) return Path.of(d);
        // Bản app desktop: thư mục cài đặt không ghi được → mặc định Documents\Studio Tool
        if (Boolean.getBoolean("ark.desktop")) return Path.of(System.getProperty("user.home"), "Documents", "Studio Tool");
        // Chạy từ thư mục backend\ → lưu vào <project>\output
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        Path base = cwd.getFileName() != null && cwd.getFileName().toString().equalsIgnoreCase("backend") ? cwd.getParent() : cwd;
        return base.resolve("output");
    }

    public void setOutputDir(String dir) { props.setProperty("output_dir", dir == null ? "" : dir.trim()); }

    // ---- Virtual Portrait asset library (control-plane OpenAPI, AK/SK) ----

    public String accessKey() { return envOr("access_key", "BYTEPLUS_ACCESS_KEY"); }
    public void setAccessKey(String v) { set("access_key", v); }

    public String secretKey() { return envOr("secret_key", "BYTEPLUS_SECRET_KEY"); }
    public void setSecretKey(String v) { set("secret_key", v); }

    public String storedAccessKey() { return props.getProperty("access_key", ""); }
    public String storedSecretKey() { return props.getProperty("secret_key", ""); }

    /** Assets are isolated per project: must be the project of the API key used for video generation. */
    public String projectName() { return props.getProperty("project_name", "").trim(); }
    public void setProjectName(String v) { set("project_name", v); }

    public String openApiHost() { return props.getProperty("openapi_host", "").trim(); }

    public String assetGroup() { return props.getProperty("asset_group", "").trim(); }
    public void setAssetGroup(String v) { set("asset_group", v); }

    public boolean autoPush() { return Boolean.parseBoolean(props.getProperty("auto_push", "true")); }
    public void setAutoPush(boolean v) { props.setProperty("auto_push", String.valueOf(v)); }

    /** Bucket TOS riêng tư app tự tạo để đưa ảnh trên máy lên Virtual Portrait (CreateAsset chỉ nhận URL). */
    public String tosBucket() { return props.getProperty("tos_bucket", "").trim(); }
    public void setTosBucket(String v) { set("tos_bucket", v); }

    public String tosRegion() {
        String r = props.getProperty("tos_region", "").trim();
        return r.isEmpty() ? "ap-southeast-1" : r;
    }

    // ---- BOTSD (botsd.pro) – nguồn tạo video thứ hai, đăng nhập bằng tài khoản BOTSD ----

    public String botsdBaseUrl() {
        String u = props.getProperty("botsd_base_url", "").trim();
        return u.isEmpty() ? "https://botsd.pro" : u;
    }

    public String botsdUsername() { return props.getProperty("botsd_username", "").trim(); }
    public void setBotsdUsername(String v) { set("botsd_username", v); }

    public String botsdPassword() { return props.getProperty("botsd_password", ""); }
    public void setBotsdPassword(String v) { props.setProperty("botsd_password", v == null ? "" : v); }

    /** clientToken nhận khi đăng nhập (hết hạn → app tự đăng nhập lại bằng tài khoản đã lưu). */
    public String botsdToken() { return props.getProperty("botsd_token", "").trim(); }
    public void setBotsdToken(String v) { set("botsd_token", v); }

    // ---- Muse (muse.ai) – tạo video bằng tài khoản Muse của người dùng, app điều khiển Chrome riêng (không có API) ----

    /** Proxy host:port cho Chrome Muse (vd VPN Mỹ chạy trên máy); trống = mạng thường. */
    public String museProxy() { return props.getProperty("muse_proxy", "").trim(); }
    public void setMuseProxy(String v) { set("muse_proxy", v); }

    /** Số video mỗi tài khoản Muse tạo được mỗi tuần trước khi hết lượt (0 = không giới hạn). */
    public int museVideoLimit() {
        try {
            return Math.max(0, Integer.parseInt(props.getProperty("muse_video_limit", "5").trim()));
        } catch (NumberFormatException e) {
            return 10;
        }
    }
    public void setMuseVideoLimit(int v) { set("muse_video_limit", String.valueOf(Math.max(0, v))); }

    /** Tài khoản Muse hết lượt thì chờ bao nhiêu giờ mới dùng lại (Muse giới hạn theo tuần → mặc định 168 giờ = 7 ngày). */
    public int museCooldownHours() {
        try {
            return Math.max(1, Integer.parseInt(props.getProperty("muse_cooldown_hours", "168").trim()));
        } catch (NumberFormatException e) {
            return 168;
        }
    }
    public void setMuseCooldownHours(int v) { set("muse_cooldown_hours", String.valueOf(Math.max(1, v))); }
    public long museCooldownMs() { return museCooldownHours() * 3_600_000L; }

    /** Nước mà IP của Chrome Muse phải ra (Muse chặn tạo video theo khu vực); mặc định US, "-" = không kiểm tra. */
    public String museCountry() {
        String c = props.getProperty("muse_country", "US").trim();
        return "-".equals(c) ? "" : c.toUpperCase();
    }

    /** Số clip chạy cùng lúc trên MỖI tài khoản Muse (mặc định 1 cho ổn định: nhiều tab 1 hồ sơ Chrome dễ xung đột). */
    public int museMaxParallel() {
        try {
            return Math.max(1, Math.min(10, Integer.parseInt(props.getProperty("muse_max_parallel", "1").trim())));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
    public void setMuseMaxParallel(int v) { set("muse_max_parallel", String.valueOf(Math.max(1, Math.min(10, v)))); }

    /**
     * Hàng chờ tài khoản Muse (26/12/2026): nhập 100 tài khoản nhưng chỉ giữ {@link #museActiveLimit()} hồ sơ Chrome đang dùng;
     * tài khoản hết lượt / lỗi → xoá hồ sơ (đỡ tốn ổ đĩa), đăng nhập tài khoản kế tiếp trong hàng chờ.
     */
    public boolean museRotate() { return Boolean.parseBoolean(props.getProperty("muse_rotate", "true")); }
    public void setMuseRotate(boolean v) { set("muse_rotate", String.valueOf(v)); }

    /** Số tài khoản Muse đang dùng (có hồ sơ Chrome, đã đăng nhập) cùng lúc khi bật hàng chờ. */
    public int museActiveLimit() {
        try {
            return Math.max(1, Math.min(50, Integer.parseInt(props.getProperty("muse_active_limit", "15").trim())));
        } catch (NumberFormatException e) {
            return 15;
        }
    }
    public void setMuseActiveLimit(int v) { set("muse_active_limit", String.valueOf(Math.max(1, Math.min(50, v)))); }

    /** Hàng chờ đăng nhập bao nhiêu tài khoản cùng lúc. */
    public int museRotateParallel() {
        try {
            return Math.max(1, Math.min(10, Integer.parseInt(props.getProperty("muse_rotate_parallel", "4").trim())));
        } catch (NumberFormatException e) {
            return 4;
        }
    }
    public void setMuseRotateParallel(int v) { set("muse_rotate_parallel", String.valueOf(Math.max(1, Math.min(10, v)))); }

    // ---- 888API (888api.xin) – nguồn tạo video thứ ba, xác thực bằng API key "sk-…" ----

    public String api888BaseUrl() {
        String u = props.getProperty("api888_base_url", "").trim();
        return u.isEmpty() ? "https://888api.xin" : u;
    }

    public String api888Key() { return props.getProperty("api888_key", "").trim(); }
    public void setApi888Key(String v) { set("api888_key", v); }

    /** Nơi để link ảnh tham chiếu cho 888API (chỉ nhận link HTTPS): TOS (bucket riêng tư BytePlus, mặc định) hoặc LITTERBOX. */
    public String api888ImageHost() {
        String h = props.getProperty("api888_image_host", "").trim();
        return h.isEmpty() ? "TOS" : h;
    }
    public void setApi888ImageHost(String v) { set("api888_image_host", v); }

    // ---- boyesir.com – nguồn tạo video, xác thực bằng API key "sk-…" ----

    public String boyesirBaseUrl() {
        String u = props.getProperty("boyesir_base_url", "").trim();
        return u.isEmpty() ? "https://boyesir.com" : u;
    }

    public String boyesirKey() { return props.getProperty("boyesir_key", "").trim(); }
    public void setBoyesirKey(String v) { set("boyesir_key", v); }

    // ---- 1Route (1route.dev) – video Seedance (video.1route.dev) + ảnh (api.1route.dev), key riêng cho mỗi nhóm ----

    public String onerouteVideoKey() { return props.getProperty("oneroute_video_key", "").trim(); }
    public void setOnerouteVideoKey(String v) { set("oneroute_video_key", v); }
    public String onerouteImageKey() { return props.getProperty("oneroute_image_key", "").trim(); }
    public void setOnerouteImageKey(String v) { set("oneroute_image_key", v); }

    // ---- Vipprompt / 狼帧 (vipprompt.cn) – một key dùng chung cho video + ảnh ----

    public String vippromptKey() { return props.getProperty("vipprompt_key", "").trim(); }
    public void setVippromptKey(String v) { set("vipprompt_key", v); }

    /** Đọc / ghi cài đặt tự do (các khoá veo_*). */
    public String getString(String key, String def) {
        String v = props.getProperty(key);
        return v == null ? def : v.trim();
    }

    public int getInt(String key, int def) {
        try {
            return Integer.parseInt(props.getProperty(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public void setString(String key, String value) { set(key, value); }

    private void set(String k, String v) { props.setProperty(k, v == null ? "" : v.trim()); }

    private String envOr(String key, String env) {
        String v = props.getProperty(key, "").trim();
        if (v.isEmpty()) {
            String e = System.getenv(env);
            if (e != null) v = e.trim();
        }
        return v;
    }
}
