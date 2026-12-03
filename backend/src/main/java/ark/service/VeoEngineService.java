package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.desktop.DesktopLauncher;
import ark.integration.veo.VeoClient;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Engine Veo = mã Vidora Studio (Node.js) nằm trong thư mục veo-engine của Studio Tool. Engine giữ tài khoản Google Flow,
 * cookie, proxy, Chrome lấy captcha; backend chỉ gửi clip và nhận video qua HTTP 127.0.0.1:&lt;cổng&gt;.
 * <p>
 * Backend tự bật engine khi cần (lần đầu tự chạy npm install), dữ liệu engine ở %USERPROFILE%\.studio-tool\veo
 * (tài khoản, cookie, log) – không nằm trong thư mục mã. Tắt backend thì tắt luôn engine do backend bật.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VeoEngineService {
    /** Model Veo dùng được cho kịch bản (theo Vidora: studioScope.VIDEO_MODELS). */
    public record VeoModel(String id, String name, int maxImages, boolean ultraOnly, String note) {}

    public static final List<VeoModel> MODELS = List.of(
            new VeoModel("veo_3_lite", "Veo 3 Lite", 3, false, "8 giây, tối đa 3 ảnh tham chiếu, Pro / Ultra"),
            new VeoModel("veo_3_1_t2v_lite_low_priority", "Veo 0 credit (Ultra)", 3, true,
                    "Chỉ tài khoản Ultra; có ảnh 8 giây, không ảnh 4/6/8 giây"),
            new VeoModel("omi-1.2", "Omni 1.2", 10, false, "4/6/8/10/15 giây, tối đa 10 ảnh tham chiếu"));

    public static final String DEFAULT_MODEL = "veo_3_lite";

    public static VeoModel model(String id) {
        return MODELS.stream().filter(m -> m.id().equals(id)).findFirst().orElse(MODELS.get(0));
    }

    /** Thời lượng gốc model nhận (giống videoDurations.allowed của engine). */
    public static List<Integer> allowedSeconds(String modelId, boolean textVideo) {
        if (modelId.startsWith("omi")) return List.of(4, 6, 8, 10, 15);
        boolean zero = modelId.contains("low_priority");
        return zero && textVideo ? List.of(4, 6, 8) : List.of(8);
    }

    /** Thời lượng kịch bản → thời lượng gốc gần nhất không ngắn hơn (dài quá thì lấy tối đa). */
    public static int seconds(String modelId, int wanted, boolean textVideo) {
        List<Integer> list = allowedSeconds(modelId, textVideo);
        if (wanted <= 0) return list.contains(8) ? 8 : list.get(list.size() - 1);
        for (int s : list) if (s >= wanted) return s;
        return list.get(list.size() - 1);
    }

    private final Config config;

    private volatile Process process;
    private volatile String state = "Chưa bật";
    private volatile String lastError;
    private volatile Instant startedAt;
    private final Object startLock = new Object();

    public VeoClient client() {
        return new VeoClient(config.veoPort());
    }

    public boolean alive() {
        return client().alive();
    }

    /** Thư mục dữ liệu của engine (tài khoản, cookie, log, Chrome profile). */
    public Path dataDir() {
        return DesktopLauncher.home().resolve("veo");
    }

    /** Thư mục mã engine (có server.js); null nếu không tìm thấy. */
    public Path engineDir() {
        List<Path> candidates = new ArrayList<>();
        if (!config.veoEngineDir().isEmpty()) candidates.add(Path.of(config.veoEngineDir()));
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        candidates.add(cwd.resolve("veo-engine"));
        if (cwd.getParent() != null) candidates.add(cwd.getParent().resolve("veo-engine"));
        String app = System.getProperty("jpackage.app-path");
        if (app != null) {
            Path dir = Path.of(app).toAbsolutePath().getParent();
            candidates.add(dir.resolve("app").resolve("veo-engine"));
            candidates.add(dir.resolve("veo-engine"));
        }
        for (Path p : candidates) if (Files.isRegularFile(p.resolve("server.js"))) return p.toAbsolutePath().normalize();
        return null;
    }

    private String node() {
        if (!config.nodePath().isEmpty()) return config.nodePath();
        return "node";
    }

    private String npm() {
        if (!config.nodePath().isEmpty()) {
            Path dir = Path.of(config.nodePath()).getParent();
            if (dir != null) {
                Path cmd = dir.resolve(isWindows() ? "npm.cmd" : "npm");
                if (Files.exists(cmd)) return cmd.toString();
            }
        }
        return isWindows() ? "npm.cmd" : "npm";
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /**
     * Engine đang chạy thì thôi; chưa chạy thì bật (cài thư viện nếu thiếu) và chờ tới khi trả lời.
     *
     * @throws IllegalStateException nếu không bật được (thiếu Node, thiếu thư mục engine, tắt tự bật…)
     */
    public void ensureRunning() throws InterruptedException {
        if (alive()) {
            state = "Đang chạy";
            return;
        }
        synchronized (startLock) {
            if (alive()) return;
            if (!config.veoAutoStart()) {
                throw new IllegalStateException("Engine Veo chưa chạy (cổng " + config.veoPort()
                        + ") – bật engine ở Cài đặt › Veo, hoặc bật “Tự bật engine”");
            }
            if (process != null && process.isAlive()) {
                waitAlive(90);
                return;
            }
            start();
            waitAlive(180);
        }
    }

    private void waitAlive(int seconds) throws InterruptedException {
        for (int i = 0; i < seconds; i++) {
            if (alive()) {
                state = "Đang chạy";
                return;
            }
            if (process != null && !process.isAlive()) {
                state = "Đã tắt";
                throw new IllegalStateException("Engine Veo tắt ngay khi bật (mã " + process.exitValue() + ") – xem log "
                        + dataDir().resolve("engine.log"));
            }
            Thread.sleep(1000);
        }
        throw new IllegalStateException("Engine Veo chưa trả lời sau " + seconds + " giây – xem log " + dataDir().resolve("engine.log"));
    }

    private void start() throws InterruptedException {
        Path dir = engineDir();
        if (dir == null) {
            lastError = "Không tìm thấy thư mục veo-engine (có server.js) – nhập đường dẫn ở Cài đặt › Veo";
            throw new IllegalStateException(lastError);
        }
        try {
            Files.createDirectories(dataDir());
            Path logFile = dataDir().resolve("engine.log");
            if (!Files.isDirectory(dir.resolve("node_modules"))) {
                state = "Đang cài thư viện cho engine Veo (npm install, lần đầu vài phút)…";
                log.info("Veo engine: npm install in {}", dir);
                Process install = new ProcessBuilder(npm(), "install", "--no-audit", "--no-fund")
                        .directory(dir.toFile())
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()))
                        .start();
                if (!install.waitFor(20, java.util.concurrent.TimeUnit.MINUTES) || install.exitValue() != 0) {
                    install.destroyForcibly();
                    lastError = "npm install của engine Veo lỗi – xem log " + logFile;
                    state = "Lỗi";
                    throw new IllegalStateException(lastError);
                }
            }
            state = "Đang bật…";
            ProcessBuilder pb = new ProcessBuilder(node(), "server.js")
                    .directory(dir.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
            Map<String, String> env = pb.environment();
            env.put("PORT", String.valueOf(config.veoPort()));
            env.put("HOST", "127.0.0.1");
            env.put("VIDORA_HOME", dataDir().toString());
            env.remove("FLOW_API_MODE");
            process = pb.start();
            startedAt = Instant.now();
            lastError = null;
            log.info("Veo engine started: pid {} port {} dir {}", process.pid(), config.veoPort(), dir);
        } catch (IOException e) {
            state = "Lỗi";
            lastError = "Không chạy được Node.js (" + node() + "): " + e.getMessage()
                    + " – cài Node.js 20+ (nodejs.org) hoặc nhập đường dẫn node.exe ở Cài đặt › Veo";
            throw new IllegalStateException(lastError, e);
        }
    }

    /** Bật engine ở luồng nền (nút “Bật engine” – không chờ). */
    public void startAsync() {
        Thread t = new Thread(() -> {
            try {
                ensureRunning();
            } catch (Exception e) {
                lastError = e.getMessage();
                log.warn("Veo engine start failed: {}", e.getMessage());
            }
        }, "veo-engine-start");
        t.setDaemon(true);
        t.start();
    }

    public synchronized void stop() {
        Process p = process;
        process = null;
        if (p != null && p.isAlive()) {
            p.descendants().forEach(ProcessHandle::destroy);
            p.destroy();
            try {
                if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.descendants().forEach(ProcessHandle::destroyForcibly);
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        state = "Đã tắt";
    }

    public Map<String, Object> status() {
        boolean alive = alive();
        Path dir = engineDir();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("running", alive);
        m.put("state", alive ? "Đang chạy" : state);
        m.put("managed", process != null && process.isAlive());
        m.put("port", config.veoPort());
        m.put("url", "http://127.0.0.1:" + config.veoPort() + "/");
        m.put("engineDir", dir == null ? null : dir.toString());
        m.put("engineDirSetting", config.veoEngineDir());
        m.put("nodePath", config.nodePath());
        m.put("autoStart", config.veoAutoStart());
        m.put("dataDir", dataDir().toString());
        m.put("installed", dir != null && Files.isDirectory(dir.resolve("node_modules")));
        if (lastError != null && !alive) m.put("error", lastError);
        if (startedAt != null) m.put("startedAt", startedAt.toString());
        return m;
    }

    /** Tài khoản Google Flow trong engine (tên, pro / ultra, trạng thái). Engine chưa chạy → danh sách rỗng. */
    public List<Map<String, Object>> accounts() {
        if (!alive()) return List.of();
        try {
            return client().accounts();
        } catch (Exception e) {
            log.debug("Veo accounts: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * Tài khoản dùng cho dự án: danh sách chọn trong dự án (bỏ tài khoản đã xoá); trống = mọi tài khoản Pro / Ultra còn đăng nhập.
     * Model 0 credit chỉ lấy Ultra.
     */
    public List<String> accountsFor(String chosen, VeoModel model) {
        List<Map<String, Object>> all = accounts();
        List<String> out = new ArrayList<>();
        List<String> wanted = chosen == null || chosen.isBlank() ? List.of()
                : java.util.Arrays.stream(chosen.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        for (Map<String, Object> a : all) {
            String name = String.valueOf(a.get("name"));
            String type = String.valueOf(a.get("type"));
            if (!"pro".equals(type) && !"ultra".equals(type)) continue;
            if (model.ultraOnly() && !"ultra".equals(type)) continue;
            if (!wanted.isEmpty() ? wanted.contains(name) : !"expired".equals(a.get("status"))) out.add(name);
        }
        return out;
    }

    @PreDestroy
    void shutdown() {
        stop();
    }
}
