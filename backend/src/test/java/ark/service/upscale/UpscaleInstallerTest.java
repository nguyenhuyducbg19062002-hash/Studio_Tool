package ark.service.upscale;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpscaleInstallerTest {
    @TempDir
    Path tmp;

    private Path zip(String... names) throws IOException {
        Path z = tmp.resolve("t.zip");
        try (OutputStream o = Files.newOutputStream(z); ZipOutputStream zo = new ZipOutputStream(o)) {
            for (String n : names) {
                zo.putNextEntry(new ZipEntry(n));
                if (!n.endsWith("/")) zo.write(new byte[] {1, 2, 3});
                zo.closeEntry();
            }
        }
        return z;
    }

    @Test
    void ffmpegPackageIsFlattenedToBin() throws Exception {
        Path dir = tmp.resolve("ffmpeg");
        UpscaleInstaller.unzip(zip("ffmpeg-n8.1-latest-win64-gpl-shared-8.1/bin/ffmpeg.exe",
                "ffmpeg-n8.1-latest-win64-gpl-shared-8.1/bin/ffprobe.exe", "ffmpeg-n8.1-latest-win64-gpl-shared-8.1/bin/avcodec-62.dll"), dir);
        UpscaleInstaller.flattenFfmpeg(dir);
        assertTrue(Files.isRegularFile(dir.resolve("bin/ffmpeg.exe")));
        assertTrue(Files.isRegularFile(dir.resolve("bin/ffprobe.exe")));
        assertTrue(Files.isRegularFile(dir.resolve("bin/avcodec-62.dll")));
        UpscaleInstaller.flattenFfmpeg(dir); // đã phẳng thì giữ nguyên
        assertTrue(Files.isRegularFile(dir.resolve("bin/ffmpeg.exe")));
    }

    @Test
    void video2xZipExtractsFlat() throws Exception {
        Path dir = tmp.resolve("video2x");
        UpscaleInstaller.unzip(zip("video2x.exe", "models/realesrgan/realesrgan-plus-x4.bin"), dir);
        assertTrue(UpscaleInstaller.find(dir, "video2x.exe").isPresent());
    }

    @Test
    void zipSlipIsRejected() throws Exception {
        Path z = zip("../evil.exe");
        assertThrows(IOException.class, () -> UpscaleInstaller.unzip(z, tmp.resolve("x")));
    }

    /** 02/01/2027: gói tải về phải đúng mã đã ghim, sai thì không giải nén và không đụng bản đang có. */
    @Test
    void downloadWithAnotherHashIsRejected() throws Exception {
        byte[] body = Files.readAllBytes(zip("tool.exe"));
        var http = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/", x -> {
            x.sendResponseHeaders(200, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        http.start();
        try {
            String url = "http://127.0.0.1:" + http.getAddress().getPort() + "/t.zip";
            Path dir = tmp.resolve("tools").resolve("tool");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("cu.txt"), "bản đang dùng");
            UpscaleInstaller in = new UpscaleInstaller(m -> { }, () -> false);
            assertThrows(IOException.class, () -> in.install(new UpscaleInstaller.Tool("Thử", url, "0".repeat(64)), dir));
            assertTrue(Files.exists(dir.resolve("cu.txt")));
            String real = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(body));
            in.install(new UpscaleInstaller.Tool("Thử", url, real), dir);
            assertTrue(Files.isRegularFile(dir.resolve("tool.exe")));
        } finally {
            http.stop(0);
        }
    }

    /** App dừng việc nền thì đang tải cũng dừng, không để lại gói dở. */
    @Test
    void downloadStopsWithTheApp() throws Exception {
        var http = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/", x -> {
            x.sendResponseHeaders(200, 1000L << 20);
            try {
                for (byte[] b = new byte[1 << 16]; ; Thread.sleep(5)) x.getResponseBody().write(b);
            } catch (Exception e) {
                x.close();
            }
        });
        http.start();
        try {
            long end = System.currentTimeMillis() + 500;
            UpscaleInstaller in = new UpscaleInstaller(m -> { }, () -> System.currentTimeMillis() > end);
            Path dir = tmp.resolve("tools").resolve("tool");
            String url = "http://127.0.0.1:" + http.getAddress().getPort() + "/t.zip";
            org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> assertThrows(
                    ark.service.access.WorkGate.Stopped.class, () -> in.install(new UpscaleInstaller.Tool("Thử", url, null), dir)));
            try (var left = Files.list(dir.getParent())) {
                assertTrue(left.findAny().isEmpty());
            }
        } finally {
            http.stop(0);
        }
    }

    @Test
    void downloadsArePinnedToOneVersion() {
        for (UpscaleInstaller.Tool t : new UpscaleInstaller.Tool[] {UpscaleInstaller.VIDEO2X, UpscaleInstaller.FFMPEG, UpscaleInstaller.UV}) {
            assertTrue(!t.url().contains("latest"), t.url());
        }
    }
}
