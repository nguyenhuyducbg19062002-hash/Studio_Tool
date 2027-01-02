package ark.exception;

import java.util.List;

import lombok.Getter;

/** Gửi mới là (có thể) trả thêm tiền: chờ người dùng xác nhận rồi gửi lại yêu cầu kèm {@code payAgain = true} hoặc mã các lượt đã thấy. */
@Getter
public class PayAgainException extends RuntimeException {
    public static final String CODE = "MAYBE_PAID";

    /** Tiêu đề hộp hỏi; null = tiêu đề chung. */
    private final String title;
    /** Lượt tạo nêu trong hộp; đồng ý chỉ có giá trị với đúng các lượt này. */
    private final List<String> ids;

    public PayAgainException(String message) {
        this(null, message, null);
    }

    public PayAgainException(String title, String message, List<String> ids) {
        super(message);
        this.title = title;
        this.ids = ids;
    }
}
