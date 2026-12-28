package ark.desktop;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JOptionPane;

import org.springframework.boot.SpringApplication;

import ark.ArkStudioApplication;

/**
 * Chạy Studio Tool như app desktop (bản đóng gói jpackage, -Dark.desktop=true):
 * backend chỉ nghe 127.0.0.1:18090, giao diện mở trong cửa sổ riêng (Edge chế độ app), có biểu tượng ở khay hệ thống.
 * Dữ liệu: %USERPROFILE%\.studio-tool\{data,logs,webview} – không phụ thuộc thư mục cài đặt.
 */
public final class DesktopLauncher {
    public static final int DEFAULT_PORT = 18090;

    private DesktopLauncher() {}

    public static Path home() {
        return Path.of(System.getProperty("user.home"), ".studio-tool");
    }

    public static int port() {
        return Integer.getInteger("ark.port", DEFAULT_PORT);
    }

    public static String url() {
        return "http://127.0.0.1:" + port() + "/";
    }

    /** Giữ khoá suốt đời tiến trình: chỉ một Studio Tool chạy (bấm đúp icon 2 lần không mở 2 bản). */
    private static java.nio.channels.FileChannel lockChannel;
    private static java.nio.channels.FileLock instanceLock;

    public static void launch(String[] args) {
        System.setProperty("ark.desktop", "true");
        if (redirectToInstalledCopy(args)) System.exit(0);
        Path home = home();
        if (!acquireInstanceLock(home)) {
            // Đã có Studio Tool: chạy xong rồi → mở thêm cửa sổ
            String running = runningBuild();
            if (running != null) {
                openOrWarn(running);
                System.exit(0);
            }
            // 25/12/2026: bản kia không trả lời – đang khởi động (sẽ tự mở cửa sổ) hoặc đang tắt (vừa bấm Thoát). Trước đây thoát
            // luôn không báo gì → bấm icon không thấy gì. Chờ tối đa 20s: bản kia tắt xong (lấy được khoá) thì chạy tiếp bình thường.
            boolean got = false;
            for (int i = 0; i < 20 && !got; i++) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (runningBuild() != null) System.exit(0); // bản kia vừa khởi động xong – nó tự mở cửa sổ
                got = acquireInstanceLock(home);
            }
            if (!got) {
                JOptionPane.showMessageDialog(null, "Studio Tool đang khởi động hoặc đang tắt nhưng chưa trả lời.\n\n"
                        + "Chờ ít giây rồi mở lại. Nếu vẫn vậy: mở Task Manager, tắt tiến trình javaw (Studio Tool) rồi mở lại.",
                        "Studio Tool", JOptionPane.INFORMATION_MESSAGE);
                System.exit(0);
            }
        }
        String running = runningBuild();
        if (running != null) { // bản cũ (trước khi có khoá) đang chạy
            openOrWarn(running);
            System.exit(0);
        }
        if (System.getProperty("app.data-dir") == null) {
            System.setProperty("app.data-dir", home.resolve("data").toString().replace('\\', '/'));
        }
        // System property thắng application.properties (server.port=8090 của bản dev)
        System.setProperty("server.port", String.valueOf(port()));
        System.setProperty("logging.file.name", home.resolve("logs").resolve("studio-tool.log").toString());
        SpringApplication app = new SpringApplication(ArkStudioApplication.class);
        app.setHeadless(false); // cần AWT cho khay hệ thống / hộp thoại
        try {
            app.run(args);
        } catch (Throwable e) {
            try {
                Files.createDirectories(home.resolve("logs"));
                Files.writeString(home.resolve("logs").resolve("startup-error.log"),
                        java.time.Instant.now() + "\n" + stackTrace(e));
            } catch (IOException ignored) {
                // không ghi được log thì vẫn báo bằng hộp thoại
            }
            String why = e.getMessage() == null ? e.toString() : e.getMessage();
            if (why.contains("Port") || why.contains("already in use")) {
                why = "Cổng " + port() + " đang bị chương trình khác dùng.";
            }
            JOptionPane.showMessageDialog(null, "Không khởi động được Studio Tool:\n" + why
                    + "\n\nXem log: " + home.resolve("logs").resolve("studio-tool.log"), "Studio Tool", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }

    static final String UNINSTALL_KEY =
            "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{08F58D08-5DB7-463C-B73D-B965950AC1CC}_is1";

    /**
     * Bản này được mở từ một thư mục KHÁC thư mục cài chính thức (lối tắt / ghim taskbar cũ, bản sao chép tay…) mà bản đã cài
     * KHÔNG cũ hơn bản này → mở bản đã cài rồi thoát. Trước đây cài bản mới vào %LOCALAPPDATA% nhưng lối tắt cũ vẫn chạy bản ở D:\…
     * nên "cập nhật xong vẫn là bản cũ". Bản này mới hơn bản đã cài (giải nén zip bản mới rồi "Chạy thử", thư mục build-desktop…)
     * → chạy chính bản này, không mở bản cài cũ.
     * @return true nếu đã chuyển sang bản cài chính thức (bản này cần thoát)
     */
    static boolean redirectToInstalledCopy(String[] args) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win") || Boolean.getBoolean("ark.noRedirect")) return false;
        Path runtime = Path.of(System.getProperty("java.home", "")).toAbsolutePath().normalize();
        // chỉ bản đóng gói (<thư mục cài>\runtime); chạy từ IDE / mvn thì bỏ qua
        if (runtime.getFileName() == null || !runtime.getFileName().toString().equalsIgnoreCase("runtime")) return false;
        Path here = runtime.getParent();
        Path installed = installedDir();
        if (installed == null || here == null || samePath(here, installed)) return false;
        Path javaw = installed.resolve("runtime").resolve("bin").resolve("javaw.exe");
        Path jar = installed.resolve("app").resolve("studio-tool-backend.jar");
        if (!Files.isRegularFile(javaw) || !Files.isRegularFile(jar)) return false;
        if (!installedIsAtLeastThis(jar)) return false;
        List<String> cmd = new ArrayList<>(List.of(javaw.toString(), "-Dark.desktop=true", "-Dfile.encoding=UTF-8", "-XX:MaxRAMPercentage=30", "-XX:+UseStringDeduplication",
                "-Dark.noRedirect=true", "-jar", jar.toString()));
        cmd.addAll(List.of(args));
        try {
            new ProcessBuilder(cmd).directory(installed.toFile()).start();
            return true;
        } catch (IOException e) {
            return false; // không mở được bản cài → vẫn chạy bản này
        }
    }

    /** Bản đã cài (đọc build-info trong jar) không cũ hơn bản đang chạy. Không đọc được → coi như cũ (chạy bản này). */
    static boolean installedIsAtLeastThis(Path installedJar) {
        java.util.Properties p = new java.util.Properties();
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(installedJar.toFile())) {
            java.util.zip.ZipEntry e = z.getEntry("META-INF/build-info.properties");
            if (e == null) e = z.getEntry("BOOT-INF/classes/META-INF/build-info.properties");
            if (e == null) return false;
            try (java.io.InputStream in = z.getInputStream(e)) {
                p.load(in);
            }
        } catch (IOException e) {
            return false;
        }
        return notOlder(p.getProperty("build.version"), p.getProperty("build.time"), AppVersion.version(),
                java.util.Objects.toString(AppVersion.buildTime(), ""));
    }

    /** Bản (version a, build lúc ta) không cũ hơn bản (b, tb)? Cùng số phiên bản thì so thời điểm build (ISO-8601). */
    static boolean notOlder(String a, String ta, String b, String tb) {
        if (a == null) return false;
        if (ark.service.UpdateService.isNewer(b, a)) return false;
        if (ark.service.UpdateService.isNewer(a, b)) return true;
        // so theo thời điểm, không so chuỗi: ISO-8601 bỏ phần lẻ giây khi bằng 0 ("…08Z" vs "…08.500Z")
        java.time.Instant x = instant(ta), y = instant(tb);
        if (x == null) return false;
        return y == null || !x.isBefore(y);
    }

    private static java.time.Instant instant(String t) {
        try {
            return t == null || t.isBlank() ? null : java.time.Instant.parse(t.trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /** Thư mục cài chính thức (mục gỡ cài đặt của Setup.exe / install-desktop.ps1), null nếu chưa cài. */
    static Path installedDir() {
        try {
            Process p = new ProcessBuilder("reg", "query", UNINSTALL_KEY, "/v", "InstallLocation").redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.Charset.defaultCharset());
            if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) || p.exitValue() != 0) return null;
            return parseRegValue(out, "InstallLocation");
        } catch (Exception e) {
            return null;
        }
    }

    static Path parseRegValue(String regOutput, String name) {
        for (String line : regOutput.split("\\R")) {
            String t = line.trim();
            if (!t.startsWith(name + " ")) continue;
            int i = t.indexOf("REG_SZ");
            if (i < 0) continue;
            String v = t.substring(i + "REG_SZ".length()).trim();
            while (v.endsWith("\\")) v = v.substring(0, v.length() - 1);
            return v.isEmpty() ? null : Path.of(v);
        }
        return null;
    }

    static boolean samePath(Path a, Path b) {
        try {
            return Files.isSameFile(a, b);
        } catch (IOException e) {
            return a.toAbsolutePath().normalize().toString().equalsIgnoreCase(b.toAbsolutePath().normalize().toString());
        }
    }

    /** @return false nếu một Studio Tool khác đang giữ khoá (đang chạy hoặc đang khởi động) */
    static boolean acquireInstanceLock(Path home) {
        try {
            Files.createDirectories(home);
            lockChannel = java.nio.channels.FileChannel.open(home.resolve("app.lock"),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
            instanceLock = lockChannel.tryLock();
            if (instanceLock == null) { // thử lại nhiều lần khi chờ bản kia tắt: không để rò file handle
                lockChannel.close();
                lockChannel = null;
            }
            return instanceLock != null;
        } catch (java.nio.channels.OverlappingFileLockException e) {
            return false;
        } catch (IOException e) {
            return true; // không tạo được file khoá → vẫn cho chạy (cổng 18090 vẫn chặn bản thứ hai)
        }
    }

    private static String stackTrace(Throwable e) {
        java.io.StringWriter w = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(w));
        return w.toString();
    }

    /** Có Studio Tool (không phải chương trình khác) đang nghe ở cổng của app không. */
    static boolean isRunning() {
        return runningBuild() != null;
    }

    /**
     * Nội dung ping của Studio Tool đang chạy (null nếu không có). Bản cũ trước 1.1.0 không trả về "build".
     */
    static String runningBuild() {
        // Mở được cổng = không ai đang nghe → khỏi chờ hết hạn kết nối (~1 giây mỗi lần mở app trên Windows)
        try (java.net.ServerSocket free = new java.net.ServerSocket(port(), 1, java.net.InetAddress.getByAddress(new byte[] {127, 0, 0, 1}))) {
            return null;
        } catch (IOException e) {
            // có chương trình đang nghe → hỏi xem có phải Studio Tool không
        }
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url() + "api/v1/app/ping"))
                    .timeout(Duration.ofSeconds(2)).GET().build(), HttpResponse.BodyHandlers.ofString());
            return r.statusCode() == 200 && r.body().contains("studio-tool") ? r.body() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Đang chạy đúng bản này → mở thêm cửa sổ. Đang chạy bản KHÁC (thường là bản cũ còn chạy nền ở khay sau khi cài bản mới)
     * → báo người dùng thoát bản đó, không mở cửa sổ tới giao diện cũ.
     */
    static void openOrWarn(String pingBody) {
        if (pingBody.contains(AppVersion.build())) {
            openWindow();
            return;
        }
        JOptionPane.showMessageDialog(null,
                "Một bản Studio Tool khác (bản cũ) vẫn đang chạy nền nên chưa mở được bản " + AppVersion.version() + " vừa cài.\n\n"
                        + "Cách sửa: bấm biểu tượng Studio Tool ở khay hệ thống (Windows: góc phải thanh taskbar, có thể nằm trong mũi tên ^; Mac: thanh menu trên cùng)"
                        + " › Thoát, rồi mở lại Studio Tool.\n\nClip đang tạo dở không mất: mở lại rồi bấm Chạy để theo dõi tiếp.",
                "Studio Tool", JOptionPane.WARNING_MESSAGE);
    }

    /**
     * Mở giao diện trong cửa sổ riêng: Edge (có sẵn trên Windows) / Chrome chế độ --app với hồ sơ riêng của app.
     * Không có trình duyệt nào → mở bằng trình duyệt mặc định. Trả về tiến trình trình duyệt (null nếu không theo dõi được).
     */
    public static Process openWindow() {
        Path browser = findBrowser();
        try {
            if (browser != null) {
                List<String> cmd = new ArrayList<>(List.of(browser.toString(),
                        // ?v=<mã build>: mỗi bản cài mới là một địa chỉ mới → Edge không dùng trang cũ đã lưu từ bản trước
                        "--app=" + url() + "?v=" + java.net.URLEncoder.encode(AppVersion.build(), java.nio.charset.StandardCharsets.UTF_8),
                        "--user-data-dir=" + home().resolve("webview"),
                        "--no-first-run", "--no-default-browser-check",
                        "--disable-features=Translate,msTranslation",
                        "--window-size=1500,950"));
                return new ProcessBuilder(cmd).start();
            }
            if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().browse(URI.create(url()));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Không mở được cửa sổ: " + e.getMessage() + "\nMở trình duyệt tới " + url(),
                    "Studio Tool", JOptionPane.WARNING_MESSAGE);
        }
        return null;
    }

    static Path findBrowser() {
        List<Path> candidates = new ArrayList<>();
        if (System.getProperty("os.name", "").toLowerCase().contains("mac")) {
            // macOS: Chrome / Edge chế độ --app nếu có; không có thì mở trình duyệt mặc định (Safari)
            for (String base : List.of("/Applications", System.getProperty("user.home") + "/Applications")) {
                candidates.add(Path.of(base, "Google Chrome.app", "Contents", "MacOS", "Google Chrome"));
                candidates.add(Path.of(base, "Microsoft Edge.app", "Contents", "MacOS", "Microsoft Edge"));
            }
        }
        for (String env : List.of("ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA")) {
            String base = System.getenv(env);
            if (base == null) continue;
            candidates.add(Path.of(base, "Microsoft", "Edge", "Application", "msedge.exe"));
            candidates.add(Path.of(base, "Google", "Chrome", "Application", "chrome.exe"));
        }
        return candidates.stream().filter(Files::isRegularFile).findFirst().orElse(null);
    }
}
