package ark.exception;

/** Gửi mới có thể trả tiền lần hai: chờ người dùng xác nhận rồi gửi lại yêu cầu kèm {@code payAgain = true}. */
public class PayAgainException extends RuntimeException {
    public static final String CODE = "MAYBE_PAID";

    public PayAgainException(String message) {
        super(message);
    }
}
