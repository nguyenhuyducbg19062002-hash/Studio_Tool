package ark.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Service;

import ark.entity.GeneratedFile;
import lombok.RequiredArgsConstructor;

/**
 * Ảnh thu nhỏ cho lưới ảnh (thẻ ảnh tham chiếu, thư viện): ảnh gốc 2K ~700 KB → JPEG rộng 480px ~30 KB.
 * Lưu sẵn ở &lt;thư mục lưu&gt;/.thumbs/&lt;id&gt;_&lt;rộng&gt;_&lt;thời điểm sửa file&gt;.jpg (ảnh gốc đổi thì tạo ảnh mới).
 */
@Service
@RequiredArgsConstructor
public class ThumbnailService {
    private final FileLibraryService files;
    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    /** File ảnh thu nhỏ (tạo nếu chưa có); null nếu không phải ảnh / không đọc được (dùng ảnh gốc). */
    public Path thumb(Long fileId, int width) throws IOException {
        GeneratedFile f = files.get(fileId);
        Path src = files.pathOf(f);
        if (!Files.isRegularFile(src)) return null;
        int w = Math.max(64, Math.min(1024, width));
        long mtime = Files.getLastModifiedTime(src).toMillis();
        Path dir = files.root().resolve(".thumbs");
        Path out = dir.resolve(fileId + "_" + w + "_" + mtime + ".jpg");
        if (Files.isRegularFile(out)) return out;
        synchronized (locks.computeIfAbsent(out.toString(), k -> new Object())) {
            try {
                if (Files.isRegularFile(out)) return out;
                ImageDecode.Decoded d = ImageDecode.read(src, w); // giải mã thưa + giới hạn số ảnh cùng lúc (không hết bộ nhớ)
                if (d == null || d.image() == null) return null;
                if (d.width() <= w) return src; // ảnh nhỏ sẵn: dùng luôn
                BufferedImage img = d.image();
                int h = Math.max(1, (int) Math.round(img.getHeight() * (double) w / img.getWidth()));
                BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = small.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.drawImage(img, 0, 0, w, h, null);
                g.dispose();
                Files.createDirectories(dir);
                Path tmp = dir.resolve(out.getFileName() + ".tmp");
                ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
                ImageWriteParam p = writer.getDefaultWriteParam();
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionQuality(0.82f);
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(tmp.toFile())) {
                    writer.setOutput(ios);
                    writer.write(null, new IIOImage(small, null, null), p);
                } finally {
                    writer.dispose();
                }
                Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
                return out;
            } finally {
                locks.remove(out.toString());
            }
        }
    }
}
