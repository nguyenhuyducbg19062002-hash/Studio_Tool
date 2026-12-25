package ark.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

/**
 * Nhớ job tạo ảnh đã gửi lên nhà cung cấp (25/12/2026): ảnh 1Route / 888API đã nhận job (đã giữ tiền) mà lúc hỏi tiến độ
 * bị lỗi mạng / 524 thì lần thử lại theo dõi tiếp job cũ thay vì gửi job mới (tính tiền 2–3 lần).
 * Giá trị lưu ở ScriptReference.remoteJob dạng {@code <loại>:<vân tay>:<dữ liệu>}; vân tay = model + prompt + cỡ + ảnh tham
 * chiếu → người dùng đổi prompt / ảnh thì vân tay khác, job cũ bị bỏ qua.
 */
public interface ImageJobMemo {
    String get();

    void set(String value);

    ImageJobMemo NONE = new ImageJobMemo() {
        public String get() { return null; }
        public void set(String value) {}
    };

    /** Dữ liệu đã nhớ cho đúng loại + vân tay; null = không có / của lần gửi khác. */
    default String payload(String kind, String fingerprint) {
        String v = get();
        String head = kind + ":" + fingerprint + ":";
        return v != null && v.startsWith(head) ? v.substring(head.length()) : null;
    }

    default void remember(String kind, String fingerprint, String data) {
        set(kind + ":" + fingerprint + ":" + data);
    }

    default void forget() {
        set(null);
    }

    static String fingerprint(String model, String prompt, String size, List<Path> refs) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((model + "\n" + size + "\n" + prompt).getBytes(StandardCharsets.UTF_8));
            for (Path p : refs) {
                long len = Files.exists(p) ? Files.size(p) : -1;
                md.update(("\n" + p.toAbsolutePath() + "|" + len).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(md.digest(), 0, 8);
        } catch (Exception e) {
            return "x";
        }
    }
}
