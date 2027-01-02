package ark.integration.boyesir;

import java.io.IOException;

/**
 * Lỗi HTTP từ boyesir.com: 400 sai tham số (model / thời lượng / tỉ lệ), 401 key sai, 402 không đủ số dư, 404 không có task,
 * 413 file quá 50MB, 502 lỗi dịch vụ tạo (đã hoàn tiền), 504 hết giờ tạo (đã hoàn tiền).
 */
public class BoyesirException extends IOException implements ark.integration.ProviderError {
    private final int status;

    public BoyesirException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }

    /** Không đủ số dư (402 hoặc thông báo "余额" / "insufficient" / "quota"). */
    public boolean quota() {
        String m = String.valueOf(getMessage()).toLowerCase(java.util.Locale.ROOT);
        return status == 402 || m.contains("余额") || m.contains("insufficient") || m.contains("quota");
    }

    @Override
    public boolean refused() {
        return ark.integration.ProviderError.refused(status) || quota();
    }

    @Override
    public String toString() {
        return "boyesir HTTP " + status + ": " + getMessage();
    }
}
