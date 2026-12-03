package ark.service.veo;

/**
 * Veo không làm được clip vì lý do phía app (engine không bật được, hết tài khoản, quá số ảnh, ảnh sai định dạng…),
 * chưa gửi được gì lên Google. Xử lý theo {@link VeoErrorPolicy}.
 */
public class VeoGaveUp extends Exception {
    /** true = lỗi tài khoản / engine (sửa được ở trang Veo); false = clip không hợp với Veo. */
    private final boolean account;

    public VeoGaveUp(String message, boolean account, Throwable cause) {
        super(message, cause);
        this.account = account;
    }

    public boolean account() {
        return account;
    }
}
