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
}
