package ark.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.concurrent.Semaphore;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Đọc ảnh có giới hạn bộ nhớ (25/12/2026): ImageIO.read giải mã nguyên ảnh (PNG 4K ≈ 33–64 MB), ~56 luồng tạo ảnh hoặc lưới
 * Thư viện 24–200 ảnh thu nhỏ cùng lúc thì vượt -Xmx2g. Ở đây đọc kích thước trước, giải mã thưa (subsampling) xuống gần cỡ
 * cần dùng, và chỉ vài ảnh được giải mã cùng lúc.
 */
public final class ImageDecode {
    /** Số ảnh được giải mã cùng lúc trong cả app. */
    static final Semaphore SLOTS = new Semaphore(4, true);

    private ImageDecode() {}

    /** Ảnh đã đọc (có thể đã thu nhỏ khi giải mã) kèm kích thước gốc. */
    public record Decoded(BufferedImage image, int width, int height) {}

    /**
     * Đọc ảnh, giải mã thưa sao cho cạnh dài vẫn ≥ maxSide (nếu ảnh gốc lớn hơn); null = không phải ảnh / không đọc được.
     * Ném IOException khi hết bộ nhớ thay vì để lỗi lan ra cả app.
     */
    public static Decoded read(Path file, int maxSide) throws IOException {
        try {
            SLOTS.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Bị ngắt khi chờ đọc ảnh", e);
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            if (in == null) return null;
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            ImageReader reader = it.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                int step = Math.max(1, Math.max(w, h) / Math.max(1, maxSide));
                ImageReadParam param = reader.getDefaultReadParam();
                if (step > 1) param.setSourceSubsampling(step, step, 0, 0);
                return new Decoded(reader.read(0, param), w, h);
            } finally {
                reader.dispose();
            }
        } catch (OutOfMemoryError e) {
            throw new IOException("Không đủ bộ nhớ để đọc ảnh " + file.getFileName() + " – thử lại sau", e);
        } finally {
            SLOTS.release();
        }
    }
}
