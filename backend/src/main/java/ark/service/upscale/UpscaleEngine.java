package ark.service.upscale;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import ark.service.upscale.UpscaleSettings.Engine;

/**
 * Nâng một file video lên 4K bằng tool ngoài (30/12/2026):
 * <ul>
 * <li>FAST / QUALITY: Video2X (Real-ESRGAN ncnn-vulkan) phóng ×2–4, rồi ffmpeg thu về đúng cạnh ngắn {@code shortSide};</li>
 * <li>SEEDVR2: inference_cli.py của ComfyUI-SeedVR2_VideoUpscaler (chạy riêng, không cần ComfyUI), rồi ffmpeg ghép lại tiếng gốc.</li>
 * </ul>
 * Ghi ra file tạm "&lt;tên&gt;.part.mp4" cạnh file đích, xong mới đổi tên → không bao giờ để lại file 4K dở dang.
 */
final class UpscaleEngine {
    /** Lệnh đang chạy – Huỷ thì giết cả cây tiến trình. */
    static final class Cancelled extends Exception {
        Cancelled() {
            super("Đã huỷ nâng 4K");
        }
    }

    record Probe(int width, int height, boolean audio) {
        int shortSide() { return Math.min(width, height); }
    }

    private final UpscaleSettings s;
    private final Consumer<String> say;
    private final BooleanSupplier cancelled;

    UpscaleEngine(UpscaleSettings s, Consumer<String> say, BooleanSupplier cancelled) {
        this.s = s;
        this.say = say;
        this.cancelled = cancelled;
    }

    /** @return false nếu video đã sẵn ≥ 4K (không tạo file mới). */
    boolean run(Path src, Path out) throws Exception {
        Probe in = probe(src);
        int side = s.shortSide();
        if (in.shortSide() >= side) return false;
        int[] target = target(in, side);
        Files.createDirectories(out.getParent());
        // tên tạm riêng cho mỗi lần chạy: Video2X mồ côi của lần app trước (bị tắt khi cập nhật) có thể vẫn giữ file .part cũ
        String run = Long.toString(System.currentTimeMillis(), 36);
        cleanOldParts(out);
        Path tmp = out.resolveSibling(stem(out) + ".part-" + run + ".mp4");
        Path tmp2 = out.resolveSibling(stem(out) + ".part2-" + run + ".mp4");
        try {
            Engine e = s.engineEnum();
            if (e == Engine.SEEDVR2) seedvr2(src, tmp, side);
            else if (e == Engine.RTX) rtx(src, tmp, target);
            else video2x(src, tmp, e, in);
            Probe got = probe(tmp);
            boolean sizeOk = got.width() == target[0] && got.height() == target[1];
            boolean needAudio = in.audio() && !got.audio();
            if (sizeOk && !needAudio) {
                Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
            } else {
                say.accept("ffmpeg: " + (sizeOk ? "ghép tiếng gốc" : "đưa về " + target[0] + "×" + target[1]) + "…");
                List<String> cmd = new ArrayList<>(List.of(s.ffmpegCmd(), "-v", "error", "-y", "-i", tmp.toString()));
                if (needAudio) cmd.addAll(List.of("-i", src.toString(), "-map", "0:v:0", "-map", "1:a:0"));
                if (sizeOk) cmd.addAll(List.of("-c:v", "copy"));
                else cmd.addAll(List.of("-vf", "scale=" + target[0] + ":" + target[1] + ":flags=lanczos", "-c:v", "libx264", "-crf", "16",
                        "-preset", "medium", "-pix_fmt", "yuv420p"));
                cmd.addAll(List.of("-c:a", needAudio ? "aac" : "copy", "-b:a", "192k", "-movflags", "+faststart", tmp2.toString()));
                exec(cmd, null, "ffmpeg");
                Files.move(tmp2, out, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } finally {
            Files.deleteIfExists(tmp);
            Files.deleteIfExists(tmp2);
        }
    }

    /** Xoá file tạm .part* còn sót của clip này (file đang bị giữ thì để đó, lần sau xoá). */
    private static void cleanOldParts(Path out) {
        String prefix = stem(out) + ".part";
        try (java.util.stream.Stream<Path> s = Files.list(out.getParent())) {
            s.filter(p -> p.getFileName().toString().startsWith(prefix)).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // đang bị tiến trình cũ giữ
                }
            });
        } catch (IOException ignored) {
            // thư mục chưa có
        }
    }

    /**
     * Tắt Video2X / SeedVR2 mồ côi: app bị tắt (cập nhật, đóng cửa sổ) khi đang nâng thì tiến trình con vẫn chạy tiếp, chiếm
     * card đồ hoạ và giữ file tạm. Chỉ tắt tiến trình khởi động TRƯỚC app này và chạy đúng file của công cụ 4K đã cài.
     */
    static int killOrphans(UpscaleSettings s) {
        java.time.Instant appStart = ProcessHandle.current().info().startInstant().orElse(java.time.Instant.now());
        java.util.Set<String> exes = new java.util.HashSet<>();
        exes.add(Path.of(s.video2xExe()).toAbsolutePath().normalize().toString().toLowerCase());
        exes.add(s.seedvr2Python().toAbsolutePath().normalize().toString().toLowerCase());
        exes.add(UpscaleInstaller.rtxPython().toAbsolutePath().normalize().toString().toLowerCase());
        int[] n = {0};
        ProcessHandle.allProcesses().forEach(p -> {
            ProcessHandle.Info i = p.info();
            String cmd = i.command().map(c -> Path.of(c).toAbsolutePath().normalize().toString().toLowerCase()).orElse(null);
            // python.exe của venv (uv) chỉ là bộ khởi chạy, Python thật nằm ở tools/python/… → tính cả nó
            String py = UpscaleInstaller.toolsDir().resolve("python").toAbsolutePath().normalize().toString().toLowerCase();
            if (cmd == null || !(exes.contains(cmd) || cmd.startsWith(py))) return;
            if (i.startInstant().map(t -> t.isBefore(appStart)).orElse(false) && p.destroyForcibly()) n[0]++;
        });
        return n[0];
    }

    /** Kích thước đích giữ tỉ lệ: cạnh ngắn = side, cạnh dài làm tròn số chẵn. */
    static int[] target(Probe in, int side) {
        if (in.height() <= in.width()) return new int[] {even((double) in.width() * side / in.height()), side};
        return new int[] {side, even((double) in.height() * side / in.width())};
    }

    private static int even(double v) {
        return (int) Math.round(v / 2) * 2;
    }

    /** Hệ số phóng của Video2X: model nhanh có ×2/×3/×4, model đẹp chỉ ×4. */
    static int factor(Engine e, int shortSide, int side) {
        if (e == Engine.QUALITY) return 4;
        int f = (int) Math.ceil((double) side / Math.max(1, shortSide));
        return Math.max(2, Math.min(4, f));
    }

    private void video2x(Path src, Path tmp, Engine e, Probe in) throws Exception {
        int f = factor(e, in.shortSide(), s.shortSide());
        String model = e == Engine.QUALITY ? "realesrgan-plus" : "realesr-animevideov3";
        say.accept("Video2X " + model + " ×" + f + "…");
        try {
            exec(List.of(s.video2xExe(), "-i", src.toString(), "-o", tmp.toString(), "-p", "realesrgan", "--realesrgan-model", model,
                    "-s", String.valueOf(f), "-d", "0", "-c", "libx264", "--pix-fmt", "yuv420p", "-e", "crf=16", "-e", "preset=medium"),
                    Path.of(s.video2xExe()).getParent(), "Video2X");
        } catch (IOException err) {
            // 30/12/2026: Video2X 6.4 hay crash lúc tắt (0xC0000005 khi giải phóng Vulkan) SAU khi đã xử lý hết khung hình và đóng
            // file – trước đây app xoá mất file 4K đã làm xong. Có bảng tổng kết + file đủ dài như video gốc thì coi là xong.
            if (!finishedAnyway(err, src, tmp)) throw err;
            say.accept("Video2X đã xong (bỏ qua lỗi lúc tắt)");
        }
    }

    private boolean finishedAnyway(IOException e, Path src, Path tmp) {
        if (e.getMessage() == null || !e.getMessage().contains("Processing summary") || !Files.isRegularFile(tmp)) return false;
        try {
            double a = duration(src), b = duration(tmp);
            return a > 0 && b >= a - 0.5;
        } catch (Exception x) {
            return false;
        }
    }

    double duration(Path f) throws Exception {
        String out = capture(List.of(s.ffprobeCmd(), "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", f.toString()));
        return Double.parseDouble(out.trim().split("\\s+")[0]);
    }

    /** RTX Video Super Resolution (script rtxvsr_lite.py): ra thẳng đúng kích thước, kèm tiếng gốc, nén NVENC HEVC. */
    private void rtx(Path src, Path tmp, int[] target) throws Exception {
        say.accept("RTX Video Super Resolution → " + target[0] + "×" + target[1] + "…");
        Path script = UpscaleInstaller.ensureRtxScript();
        exec(List.of(UpscaleInstaller.rtxPython().toString(), "-u", script.toString(), src.toString(), tmp.toString(),
                "--width", String.valueOf(target[0]), "--height", String.valueOf(target[1]), "--quality", "ULTRA",
                "--ffmpeg", s.ffmpegCmd(), "--ffprobe", s.ffprobeCmd()), script.getParent(), "RTX VSR");
    }

    private void seedvr2(Path src, Path tmp, int side) throws Exception {
        say.accept("SeedVR2 3B → " + side + "p (lần đầu nạp model ~1 phút)…");
        exec(List.of(s.seedvr2Python().toString(), "inference_cli.py", src.toString(), "--output", tmp.toString(),
                "--dit_model", "seedvr2_ema_3b_fp8_e4m3fn.safetensors", "--resolution", String.valueOf(side),
                "--batch_size", "21", "--uniform_batch_size", "--temporal_overlap", "3",
                "--blocks_to_swap", "32", "--swap_io_components", "--dit_offload_device", "cpu", "--vae_offload_device", "cpu",
                "--vae_encode_tiled", "--vae_decode_tiled", "--video_backend", "ffmpeg"),
                Path.of(s.seedvr2Dir()), "SeedVR2");
    }

    Probe probe(Path f) throws Exception {
        String outV = capture(List.of(s.ffprobeCmd(), "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height",
                "-of", "csv=p=0", f.toString()));
        String outA = capture(List.of(s.ffprobeCmd(), "-v", "error", "-select_streams", "a", "-show_entries", "stream=index",
                "-of", "csv=p=0", f.toString()));
        String[] wh = outV.trim().split("[,\\s]+");
        if (wh.length < 2) throw new IOException("ffprobe không đọc được kích thước video " + f.getFileName() + ": " + outV.trim());
        return new Probe(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]), !outA.isBlank());
    }

    private static String capture(List<String> cmd) throws Exception {
        Process p;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("Không chạy được " + cmd.get(0) + " – cài ffmpeg (có ffprobe) hoặc điền đường dẫn trong cài đặt 4K", e);
        }
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor();
        return out;
    }

    /** Chạy lệnh, đẩy dòng tiến độ cuối lên giao diện; lỗi → ném IOException kèm vài dòng cuối. */
    private void exec(List<String> cmd, Path dir, String name) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        if (dir != null) pb.directory(dir.toFile());
        pb.environment().put("PYTHONIOENCODING", "utf-8");
        pb.environment().put("PYTHONUNBUFFERED", "1"); // SeedVR2: không có thì log dồn tới cuối, giao diện không thấy tiến độ
        if (!s.ffmpeg().isBlank()) { // SeedVR2 gọi "ffmpeg" trong PATH
            String bin = Path.of(s.ffmpeg()).getParent().toString();
            pb.environment().merge("PATH", bin, (a, b) -> b + java.io.File.pathSeparator + a);
        }
        Process p;
        try {
            p = pb.start();
        } catch (IOException e) {
            throw new IOException("Không chạy được " + name + " (" + cmd.get(0) + "): " + e.getMessage(), e);
        }
        Deque<String> tail = new ArrayDeque<>();
        Thread reader = new Thread(() -> readLines(p.getInputStream(), tail), "upscale-log");
        reader.setDaemon(true);
        reader.start();
        try {
            while (!p.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) {
                if (cancelled.getAsBoolean()) {
                    p.descendants().forEach(ProcessHandle::destroyForcibly);
                    p.destroyForcibly();
                    throw new Cancelled();
                }
            }
        } catch (InterruptedException ie) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            throw ie;
        }
        reader.join(2000);
        if (p.exitValue() != 0) {
            String last;
            synchronized (tail) {
                last = String.join(" | ", tail);
            }
            throw new IOException(name + " lỗi (mã " + p.exitValue() + "): " + last);
        }
    }

    /** Tách theo \r và \n (thanh tiến độ ghi đè bằng \r), giữ 6 dòng cuối, dòng mới nhất lên giao diện. */
    private void readLines(InputStream in, Deque<String> tail) {
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            StringBuilder b = new StringBuilder();
            int ch;
            while ((ch = r.read()) != -1) {
                if (ch == '\r' || ch == '\n') {
                    String line = b.toString().strip();
                    b.setLength(0);
                    if (line.isEmpty()) continue;
                    synchronized (tail) {
                        tail.addLast(line.length() > 300 ? line.substring(0, 300) : line);
                        while (tail.size() > 12) tail.removeFirst();
                    }
                    say.accept(line.length() > 160 ? line.substring(0, 160) : line);
                } else {
                    b.append((char) ch);
                }
            }
        } catch (IOException ignored) {
            // tiến trình đã bị giết
        }
    }

    static String stem(Path p) {
        String n = p.getFileName().toString();
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(0, i) : n;
    }
}
