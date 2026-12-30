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
    static final String VIDEO2X_URL = "https://github.com/k4yt3x/video2x/releases/download/6.4.0/video2x-windows-amd64.zip";
    static final String FFMPEG_URL = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-n8.1-latest-win64-gpl-shared-8.1.zip";

    static Path toolsDir() {
        return Path.of(System.getProperty("user.home"), ".studio-tool", "tools");
    }

    static Path video2xExe() { return toolsDir().resolve("video2x").resolve("video2x.exe"); }

    static Path ffmpegExe() { return toolsDir().resolve("ffmpeg").resolve("bin").resolve("ffmpeg.exe"); }

    static final String UV_URL = "https://github.com/astral-sh/uv/releases/latest/download/uv-x86_64-pc-windows-msvc.zip";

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
            install("uv", UV_URL, uvDir);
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
        run(List.of(uv.toString(), "pip", "install", "--python", rtxPython().toString(), "nvidia-vfx"), env, "uv pip install nvidia-vfx");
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
        Process p = pb.start();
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
        if (p.waitFor() != 0) throw new IOException(what + " lỗi (mã " + p.exitValue() + "): " + tail);
    }

    private final Consumer<String> say;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(30)).build();

    UpscaleInstaller(Consumer<String> say) {
        this.say = say;
    }

    /** Cài Video2X vào tools/video2x. @return đường dẫn video2x.exe */
    Path installVideo2x() throws Exception {
        Path dir = toolsDir().resolve("video2x");
        install("Video2X", VIDEO2X_URL, dir);
        Path exe = find(dir, "video2x.exe").orElseThrow(() -> new IOException("Gói Video2X tải về không có video2x.exe"));
        return exe;
    }

    /** Cài ffmpeg vào tools/ffmpeg (bin/ffmpeg.exe, bin/ffprobe.exe). @return đường dẫn ffmpeg.exe */
    Path installFfmpeg() throws Exception {
        Path dir = toolsDir().resolve("ffmpeg");
        install("ffmpeg", FFMPEG_URL, dir);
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

    private void install(String name, String url, Path dir) throws Exception {
        Files.createDirectories(dir.getParent());
        Path zip = dir.resolveSibling(dir.getFileName() + ".download.zip");
        Path stage = dir.resolveSibling(dir.getFileName() + ".giai-nen");
        try {
            download(name, url, zip);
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

    private void download(String name, String url, Path to) throws Exception {
        HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "StudioTool")
                .timeout(Duration.ofMinutes(60)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) throw new IOException("Tải " + name + " lỗi HTTP " + r.statusCode() + " (" + url + ")");
        long total = r.headers().firstValueAsLong("content-length").orElse(-1);
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(to)) {
            byte[] buf = new byte[1 << 16];
            long got = 0, shown = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (got - shown > 4L << 20) {
                    shown = got;
                    say.accept("Đang tải " + name + ": " + (got >> 20) + (total > 0 ? " / " + (total >> 20) : "") + " MB");
                }
            }
        }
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
