package ark.integration.flow;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Chuẩn bị ảnh tham chiếu trước khi tải lên Flow (như imageInput.js của Vidora): đọc JPEG / PNG / WebP, thu nhỏ
 * trong khung 1280×1280 (không phóng to), nền trắng cho ảnh trong suốt, lưu JPEG chất lượng 90 → base64.
 */
public final class FlowImages {
    private FlowImages() {}

    public static final int MAX_SIDE = 1280;

    public static String jpegBase64(Path file) throws IOException {
        BufferedImage src = ImageIO.read(file.toFile());
        if (src == null) {
            throw new FlowException("INVALID_IMAGE_INPUT", 0, "Không đọc được ảnh " + file.getFileName()
                    + " – tệp hỏng hoặc định dạng chưa hỗ trợ (dùng JPG / PNG / WebP)");
        }
        return Base64.getEncoder().encodeToString(jpeg(src));
    }

    static byte[] jpeg(BufferedImage src) throws IOException {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) throw new FlowException("INVALID_IMAGE_INPUT", 0, "Ảnh không có kích thước");
        double scale = Math.min(1.0, Math.min((double) MAX_SIDE / w, (double) MAX_SIDE / h));
        int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, nw, nh);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam p = writer.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(0.9f);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(out, null, null), p);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /** sha-256 của nội dung file (khoá nhớ ảnh đã tải lên). */
    public static String digest(Path file) throws IOException {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            return java.util.HexFormat.of().formatHex(d);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
