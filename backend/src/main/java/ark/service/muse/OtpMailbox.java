package ark.service.muse;

import java.util.Set;

/**
 * Hộp thư nhận mã đăng nhập Muse của một tài khoản. Cách dùng: chụp {@link #snapshot()} TRƯỚC khi bấm gửi mã trên muse.ai,
 * rồi hỏi {@link #newCode(Set)} tới khi ra mã của thư mới (thư đã có từ trước bị bỏ qua để không nhập nhầm mã cũ).
 *
 * <p>Các nguồn: {@link TempMailInbox} (link hộp thư tạm bên bán), {@link LikemmoInbox} (Hotmail/Outlook qua API likemmo).
 */
public interface OtpMailbox {
    /** Khoá nhận diện các thư đang có (đọc lỗi thì trả rỗng). */
    Set<String> snapshot();

    /** Mã của thư mới (không có trong {@code before}); null nếu chưa có. */
    String newCode(Set<String> before);

    /** Mô tả ngắn để báo lỗi (vd "hộp thư Hotmail qua likemmo"). */
    String describe();

    /** Lỗi đọc hộp thư gần nhất (null nếu không có) – để báo người dùng khi hết thời gian chờ mã. */
    default String lastError() {
        return null;
    }
}
