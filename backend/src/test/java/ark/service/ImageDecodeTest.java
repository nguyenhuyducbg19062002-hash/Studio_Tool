package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 25/12/2026: đọc ảnh lớn giải mã thưa (không giữ nguyên ảnh 4K trong bộ nhớ), vẫn biết kích thước gốc. */
class ImageDecodeTest {
    @TempDir Path dir;

    @Test
    void subsamplesLargeImage() throws Exception {
        Path p = dir.resolve("big.png");
        ImageIO.write(new BufferedImage(4000, 3000, BufferedImage.TYPE_INT_RGB), "png", p.toFile());
        ImageDecode.Decoded d = ImageDecode.read(p, 1024);
        assertEquals(4000, d.width());
        assertEquals(3000, d.height());
        assertTrue(d.image().getWidth() >= 1024 && d.image().getWidth() < 2000, "giải mã thưa: " + d.image().getWidth());
    }

    @Test
    void notAnImage() throws Exception {
        Path p = dir.resolve("x.png");
        Files.writeString(p, "khong phai anh");
        assertNull(ImageDecode.read(p, 512));
    }

    @Test
    void uploadCopyShrinksBigPng() throws Exception {
        Path p = dir.resolve("ref.png");
        BufferedImage img = new BufferedImage(3000, 2000, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2000; y++) for (int x = 0; x < 3000; x++) img.setRGB(x, y, (x * 31 + y * 17) * 2654435761L > 0 ? x * y : x ^ y);
        ImageIO.write(img, "png", p.toFile());
        assertTrue(Files.size(p) > Api888Service.UPLOAD_MAX_BYTES, "ảnh thử phải lớn hơn ngưỡng: " + Files.size(p));
        Path small = Api888Service.uploadCopy(p);
        try {
            assertTrue(!small.equals(p) && Files.size(small) < Files.size(p));
            BufferedImage out = ImageIO.read(small.toFile());
            assertTrue(Math.max(out.getWidth(), out.getHeight()) <= Api888Service.UPLOAD_MAX_SIDE);
        } finally {
            if (!small.equals(p)) Files.deleteIfExists(small);
        }
    }
}
