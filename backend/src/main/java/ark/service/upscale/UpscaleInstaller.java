package ark.service.upscale;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Tự tải công cụ nâng 4K về {@code %USERPROFILE%\.studio-tool\tools} (30/12/2026) – người dùng không phải tải / giải nén tay:
 * <ul>
 * <li>Video2X 6.4.0 bản Windows (~190 MB, GitHub k4yt3x/video2x);</li>
 * <li>ffmpeg + ffprobe (~90 MB, GitHub BtbN/FFmpeg-Builds) – chỉ khi máy chưa có ffmpeg trong PATH.</li>
 * </ul>
 * Không nhét vào bộ cài app: mỗi lần cập nhật ai cũng phải tải lại ~300 MB dù không dùng 4K. Tải vào file tạm rồi mới giải nén
 * sang thư mục tạm và đổi tên → đứt mạng giữa chừng không để lại bản cài hỏng.
 */
final class UpscaleInstaller {
    /**
     * Gói tải về, ghim một phiên bản. Đổi phiên bản thì đổi cả url lẫn mã; mã lấy từ trang phát hành chính thức (GitHub "digest"),
     * không tự tính từ file tải về. null = nhà phát hành không công bố mã.
     */
    record Tool(String name, String url, String sha256) {}

    /** Bản 6.4.0 không có mã SHA-256 công bố. */
    static final Tool VIDEO2X = new Tool("Video2X", "https://github.com/k4yt3x/video2x/releases/download/6.4.0/video2x-windows-amd64.zip", null);
    /** Bản dựng cuối tháng: BtbN giữ lâu dài, bản các ngày khác bị xoá sau khoảng hai tuần. */
    static final Tool FFMPEG = new Tool("ffmpeg", "https://github.com/BtbN/FFmpeg-Builds/releases/download/autobuild-2026-12-31-12-43/"
            + "ffmpeg-n8.1.4-54-gc9f829d653-win64-gpl-shared-8.1.zip", "db6107430089b8c09ba0b1ea90a92e866d14b86b74e7b1065103f8c37545b3c6");
    static final Tool UV = new Tool("uv", "https://github.com/astral-sh/uv/releases/download/0.14.0/uv-x86_64-pc-windows-msvc.zip",
            "4599e5fcab7f4eb1c1524c2ead0a95f825971b5d32015cdc22477193b4b7e27f");
    private static final String NVIDIA_VFX = "nvidia-vfx==0.2.1.0";

    static Path toolsDir() {
        return Path.of(System.getProperty("user.home"), ".studio-tool", "tools");
    }

    static Path video2xExe() { return toolsDir().resolve("video2x").resolve("video2x.exe"); }

    static Path ffmpegExe() { return toolsDir().resolve("ffmpeg").resolve("bin").resolve("ffmpeg.exe"); }

    static Path rtxDir() { return toolsDir().resolve("rtxvsr"); }

    static Path rtxPython() { return rtxDir().resolve(".venv").resolve("Scripts").resolve("python.exe"); }

    static Path rtxScript() { return rtxDir().resolve("rtxvsr_lite.py"); }

    /** Chép script RTX VSR (nằm trong app) ra tools/rtxvsr – mỗi bản app mới ghi lại cho khớp. */
    static Path ensureRtxScript() throws IOException {
        Files.createDirectories(rtxDir());
        try (InputStream in = UpscaleInstaller.class.getResourceAsStream("/upscale/rtxvsr_lite.py")) {
            if (in == null) throw new IOException("Thiếu upscale/rtxvsr_lite.py trong app");
            byte[] b = in.readAllBytes();
            Path p = rtxScript();
            if (!Files.isRegularFile(p) || !java.util.Arrays.equals(Files.readAllBytes(p), b)) Files.write(p, b);
            return p;
        }
    }

    /**
     * RTX Video Super Resolution: uv (~16 MB) → Python 3.12 riêng (uv tự tải, ~30 MB) → gói nvidia-vfx của NVIDIA (~540 MB).
     * Không cần PyTorch: script chép khung hình lên card bằng cudart đi kèm nvidia-vfx.
     */
    Path installRtx() throws Exception {
        ensureRtxScript();
        Path uvDir = toolsDir().resolve("uv");
        Path uv = uvDir.resolve("uv.exe");
        if (!Files.isRegularFile(uv)) {
            install(UV, uvDir);
            uv = find(uvDir, "uv.exe").orElseThrow(() -> new IOException("Gói uv tải về không có uv.exe"));
        }
        Path cache = toolsDir().resolve("uv-cache");
        java.util.Map<String, String> env = java.util.Map.of("UV_PYTHON_INSTALL_DIR", toolsDir().resolve("python").toString(),
                "UV_CACHE_DIR", cache.toString(), "UV_PYTHON_PREFERENCE", "only-managed");
        Path venv = rtxDir().resolve(".venv");
        if (!Files.isRegularFile(rtxPython())) {
            say.accept("Đang cài Python cho RTX VSR…");
            deleteTree(venv);
            run(List.of(uv.toString(), "venv", "--python", "3.12", venv.toString()), env, "uv venv");
        }
        say.accept("Đang tải gói NVIDIA RTX Video Super Resolution (~540 MB)…");
        run(List.of(uv.toString(), "pip", "install", "--python", rtxPython().toString(), NVIDIA_VFX), env, "uv pip install nvidia-vfx");
        run(List.of(rtxPython().toString(), "-c", "import nvvfx; print(nvvfx.get_sdk_version())"), env, "kiểm tra nvidia-vfx");
        try {
            run(List.of(uv.toString(), "cache", "clean"), env, "uv cache clean"); // bỏ bản sao 540 MB trong cache
        } catch (Exception ignored) {
            // không quan trọng
        }
        return rtxPython();
    }

    private void run(List<String> cmd, java.util.Map<String, String> env, String what) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().putAll(env);
        check();
        Process p = pb.start();
        killWhenStopped(p);
        StringBuilder tail = new StringBuilder();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(),
                java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty()) continue;
                tail.append(line).append(" | ");
                if (tail.length() > 1500) tail.delete(0, tail.length() - 1500);
                say.accept(what + ": " + (line.length() > 140 ? line.substring(0, 140) : line));
            }
        }
        int code = p.waitFor();
        check();
        if (code != 0) throw new IOException(what + " lỗi (mã " + p.exitValue() + "): " + tail);
    }

    private final Consumer<String> say;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(30)).build();

    /** App dừng việc nền (mất quyền / mất mạng / thoát). */
    private final java.util.function.BooleanSupplier stop;

    UpscaleInstaller(Consumer<String> say, java.util.function.BooleanSupplier stop) {
        this.say = say;
        this.stop = stop;
    }

    private void check() throws ark.service.access.WorkGate.Stopped {
        if (stop.getAsBoolean()) throw new ark.service.access.WorkGate.Stopped();
    }

    /** Lệnh tải có thể im lặng lâu (không có dòng nào để đọc): luồng riêng xem app có phải dừng không. */
    private void killWhenStopped(Process p) {
        Thread t = new Thread(() -> {
            try {
                while (!p.waitFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    if (!stop.getAsBoolean()) continue;
                    p.descendants().forEach(ProcessHandle::destroyForcibly);
                    p.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                // luồng nền, app đang tắt
            }
        }, "upscale-install-stop");
        t.setDaemon(true);
        t.start();
    }

    /** Cài Video2X vào tools/video2x. @return đường dẫn video2x.exe */
    Path installVideo2x() throws Exception {
        Path dir = toolsDir().resolve("video2x");
        install(VIDEO2X, dir);
        Path exe = find(dir, "video2x.exe").orElseThrow(() -> new IOException("Gói Video2X tải về không có video2x.exe"));
        return exe;
    }

    /** Cài ffmpeg vào tools/ffmpeg (bin/ffmpeg.exe, bin/ffprobe.exe). @return đường dẫn ffmpeg.exe */
    Path installFfmpeg() throws Exception {
        Path dir = toolsDir().resolve("ffmpeg");
        install(FFMPEG, dir);
        flattenFfmpeg(dir);
        return ffmpegExe();
    }

    /** Gói BtbN có thư mục con ffmpeg-n8.1-…/bin → đưa lên thẳng &lt;dir&gt;/bin cho đường dẫn cố định. */
    static void flattenFfmpeg(Path dir) throws IOException {
        Path exe = find(dir, "ffmpeg.exe").orElseThrow(() -> new IOException("Gói ffmpeg tải về không có ffmpeg.exe"));
        if (exe.getParent().equals(dir.resolve("bin"))) return;
        Path top = exe.getParent().getParent();
        Path tmp = dir.resolveSibling(dir.getFileName() + ".flat");
        deleteTree(tmp);
        Files.move(top, tmp);
        deleteTree(dir);
        Files.move(tmp, dir);
    }

    /** ffmpeg có trong PATH không (chạy "ffmpeg -version"). */
    static boolean onPath(String cmd) {
        try {
            Process p = new ProcessBuilder(cmd, "-version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    void install(Tool tool, Path dir) throws Exception {
        String name = tool.name();
        Files.createDirectories(dir.getParent());
        Path zip = dir.resolveSibling(dir.getFileName() + ".download.zip");
        Path stage = dir.resolveSibling(dir.getFileName() + ".giai-nen");
        try {
            String got = download(name, tool.url(), zip);
            if (tool.sha256() != null && !tool.sha256().equalsIgnoreCase(got)) {
                throw new IOException("Gói " + name + " tải về không khớp mã kiểm tra của nhà phát hành – đã bỏ, không cài");
            }
            check();
            say.accept("Đang giải nén " + name + "…");
            deleteTree(stage);
            unzip(zip, stage);
            deleteTree(dir);
            Files.move(stage, dir);
        } finally {
            Files.deleteIfExists(zip);
            deleteTree(stage);
        }
    }

    /** @return SHA-256 của file vừa tải */
    private String download(String name, String url, Path to) throws Exception {
        java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-256");
        HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "StudioTool")
                .timeout(Duration.ofMinutes(60)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) throw new IOException("Tải " + name + " lỗi HTTP " + r.statusCode() + " (" + url + ")");
        long total = r.headers().firstValueAsLong("content-length").orElse(-1);
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(to)) {
            byte[] buf = new byte[1 << 16];
            long got = 0, shown = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                check();
                out.write(buf, 0, n);
                sha.update(buf, 0, n);
                got += n;
                if (got - shown > 4L << 20) {
                    shown = got;
                    say.accept("Đang tải " + name + ": " + (got >> 20) + (total > 0 ? " / " + (total >> 20) : "") + " MB");
                }
            }
        }
        return java.util.HexFormat.of().formatHex(sha.digest());
    }

    static void unzip(Path zip, Path dir) throws IOException {
        Files.createDirectories(dir);
        Path root = dir.toAbsolutePath().normalize();
        try (ZipInputStream z = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                Path p = root.resolve(e.getName()).normalize();
                if (!p.startsWith(root)) throw new IOException("Đường dẫn lạ trong file zip: " + e.getName()); // chặn zip-slip
                if (e.isDirectory()) Files.createDirectories(p);
                else {
                    Files.createDirectories(p.getParent());
                    Files.copy(z, p, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    static Optional<Path> find(Path dir, String file) throws IOException {
        if (!Files.isDirectory(dir)) return Optional.empty();
        try (Stream<Path> s = Files.walk(dir, 4)) {
            return s.filter(p -> p.getFileName().toString().equalsIgnoreCase(file)).findFirst();
        }
    }

    static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            for (Path x : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(x);
        }
    }
}
