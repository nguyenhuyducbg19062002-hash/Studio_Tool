package ark.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ghi file cấu hình / tài khoản an toàn khi máy treo hoặc mất điện.
 *
 * <p>26/12/2026: máy tắt ngang lúc 08:50, ngay sau khi app ghi muse-accounts.json. Cả file đó lẫn bản .bak còn đúng kích thước
 * nhưng toàn byte 0, vì app ghi xong rồi đổi tên ngay mà chưa ép dữ liệu xuống ổ đĩa (Windows ghi tên file trước, ghi nội dung
 * sau). Từ giờ: ghi ra file tạm → {@code force(true)} (dữ liệu nằm hẳn trên ổ) → đổi tên một bước.
 */
public final class SafeFiles {
    private SafeFiles() {}

    /** Ghi chuỗi UTF-8 vào {@code target}: dù máy tắt ngang lúc nào thì file vẫn còn bản cũ hoặc bản mới đầy đủ. */
    public static void writeDurable(Path target, String text) throws IOException {
        writeDurable(target, text.getBytes(StandardCharsets.UTF_8));
    }

    public static void writeDurable(Path target, byte[] data) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, target.getFileName() + ".", ".tmp"); // tên riêng: 2 luồng ghi không đè nhau
        try {
            try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer b = ByteBuffer.wrap(data);
                while (b.hasRemaining()) ch.write(b);
                ch.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Chép {@code src} sang {@code dst} theo cách ghi an toàn ở trên. */
    public static void copyDurable(Path src, Path dst) throws IOException {
        writeDurable(dst, Files.readAllBytes(src));
    }

    /** File có nhưng toàn byte 0 (dấu hiệu bị hỏng do máy tắt ngang). File rỗng không tính. */
    public static boolean zeroFilled(Path f) {
        try (InputStream in = Files.newInputStream(f)) {
            byte[] buf = new byte[8192];
            boolean any = false;
            for (int n; (n = in.read(buf)) > 0;) {
                any = true;
                for (int i = 0; i < n; i++) if (buf[i] != 0) return false;
            }
            return any;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Mỗi ngày giữ một bản chụp {@code <tên>.ngay-YYYY-MM-DD} (bản đầu tiên ghi trong ngày), xoá bớt chỉ còn {@code keep} bản mới
     * nhất. Bản chụp ghi ở lúc khác với file chính và .bak nên không hỏng cùng lúc. Lỗi thì bỏ qua (chỉ là bản dự phòng).
     */
    public static void dailySnapshot(Path file, int keep) {
        try {
            if (!Files.isRegularFile(file) || zeroFilled(file)) return;
            String prefix = file.getFileName() + ".ngay-";
            Path today = file.resolveSibling(prefix + LocalDate.now());
            if (!Files.exists(today)) copyDurable(file, today);
            List<Path> all = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(file.toAbsolutePath().getParent(), prefix.replace("[", "\\[") + "*")) {
                for (Path p : ds) all.add(p);
            }
            Collections.sort(all); // tên theo ngày ISO → sắp chữ = sắp ngày
            for (int i = 0; i < all.size() - keep; i++) Files.deleteIfExists(all.get(i));
        } catch (IOException ignored) {
            // bản dự phòng – không làm hỏng lượt ghi chính
        }
    }
}
