package ark.service.upscale;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import ark.config.Config;

/**
 * Cài đặt nâng 4K, lưu trong config.properties (khoá upscale_*).
 * <ul>
 * <li>{@code enabled}: tự nâng mọi clip kịch bản xong SAU lúc bật ({@code since}) – clip cũ không tự chạy, bấm "Nâng 4K" từng clip / cả dự án;</li>
 * <li>{@code engine}: FAST (Video2X realesr-animevideov3, ~3 phút / clip 30 s trên RTX 3060), QUALITY (Video2X realesrgan-plus,
 * nét nhất nhưng ~25 lần chậm hơn), SEEDVR2 (diffusion SeedVR2 3B);</li>
 * <li>đường dẫn video2x.exe, thư mục SeedVR2 (có .venv), ffmpeg / ffprobe (trống = lấy trong PATH).</li>
 * </ul>
 */
public record UpscaleSettings(boolean enabled, String engine, Instant since, String video2xExe, String seedvr2Dir,
                              String ffmpeg, String ffprobe, int shortSide) {

    /** RTX = NVIDIA RTX Video Super Resolution (nvidia-vfx, nhân Tensor): ~41 khung/giây trên RTX 3060, ~10 lần Video2X. */
    public enum Engine { RTX, FAST, QUALITY, SEEDVR2 }

    /** Chưa chọn chế độ: máy có card NVIDIA RTX (Turing trở lên) → RTX, không thì Video2X Nhanh. */
    static Engine autoEngine() {
        return GpuInfo.rtx() ? Engine.RTX : Engine.FAST;
    }

    /** Chỗ cài mặc định trên máy làm phim (tải từ GitHub về D:/Dev/upscale). */
    static final String DEFAULT_VIDEO2X = "D:/Dev/upscale/video2x/video2x.exe";
    static final String DEFAULT_SEEDVR2 = "D:/Dev/upscale/seedvr2";

    public static UpscaleSettings read(Config real) {
        Getter c = (k, d) -> {
            String v = real.getString(k, d);
            return v == null ? d : v; // Config giả (test) trả null
        };
        String since = c.getString("upscale_since", "");
        Instant s;
        try {
            s = since.isEmpty() ? Instant.now() : Instant.parse(since);
        } catch (Exception e) {
            s = Instant.now();
        }
        // 30/12/2026: mặc định BẬT (mọi máy dùng 4K) – thiếu tool thì Upscale4kService tự tải về .studio-tool/tools
        return new UpscaleSettings(Boolean.parseBoolean(c.getString("upscale_enabled", "true")),
                (c.getString("upscale_engine", "").isBlank() ? autoEngine() : engineOf(c.getString("upscale_engine", ""))).name(), s,
                orDefault(c.getString("upscale_video2x", ""), UpscaleInstaller.video2xExe().toString(), DEFAULT_VIDEO2X),
                c.getString("upscale_seedvr2", DEFAULT_SEEDVR2),
                orDefault(c.getString("upscale_ffmpeg", ""), UpscaleInstaller.ffmpegExe().toString(), null),
                c.getString("upscale_ffprobe", ""),
                Math.max(720, Math.min(4320, intOf(c.getString("upscale_short_side", "2160")))));
    }

    private interface Getter {
        String getString(String key, String def);
    }

    private static int intOf(String v) {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return 2160;
        }
    }

    /** Đã điền thì giữ; trống thì lấy bản app tự cài nếu có, rồi tới chỗ cài tay cũ; không có gì thì bản app sẽ cài. */
    private static String orDefault(String set, String appInstalled, String legacy) {
        if (!set.isBlank()) return set;
        if (Files.isRegularFile(Path.of(appInstalled))) return appInstalled;
        if (legacy != null && Files.isRegularFile(Path.of(legacy))) return legacy;
        return legacy == null ? "" : appInstalled; // ffmpeg: trống = dùng PATH
    }

    static Engine engineOf(String v) {
        try {
            return Engine.valueOf(v == null ? "FAST" : v.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Engine.FAST;
        }
    }

    public Engine engineEnum() { return engineOf(engine); }

    String ffmpegCmd() { return ffmpeg.isBlank() ? "ffmpeg" : ffmpeg; }

    String ffprobeCmd() {
        if (!ffprobe.isBlank()) return ffprobe;
        if (!ffmpeg.isBlank()) { // cùng thư mục với ffmpeg đã chỉ định
            Path p = Path.of(ffmpeg).resolveSibling(ffmpeg.toLowerCase().endsWith(".exe") ? "ffprobe.exe" : "ffprobe");
            if (Files.isRegularFile(p)) return p.toString();
        }
        return "ffprobe";
    }

    Path seedvr2Python() { return Path.of(seedvr2Dir, ".venv", "Scripts", "python.exe"); }

    boolean video2xInstalled() { return !video2xExe.isBlank() && Files.isRegularFile(Path.of(video2xExe)); }

    boolean seedvr2Installed() {
        return !seedvr2Dir.isBlank() && Files.isRegularFile(Path.of(seedvr2Dir, "inference_cli.py")) && Files.isRegularFile(seedvr2Python());
    }

    boolean rtxInstalled() {
        return Files.isRegularFile(UpscaleInstaller.rtxPython()) && Files.isRegularFile(UpscaleInstaller.rtxScript());
    }

    /** Lý do chế độ đang chọn chưa chạy được (null = sẵn sàng). */
    String notReady() {
        if (engineEnum() == Engine.SEEDVR2) return seedvr2Installed() ? null : "Chưa có SeedVR2 ở " + seedvr2Dir + " (cần inference_cli.py và .venv)";
        if (engineEnum() == Engine.RTX) {
            if (!GpuInfo.rtx()) return "Máy không có card NVIDIA RTX – chọn chế độ Video2X";
            return rtxInstalled() ? null : "Chưa cài RTX Video Super Resolution";
        }
        return video2xInstalled() ? null : "Chưa có video2x.exe ở " + video2xExe;
    }
}
