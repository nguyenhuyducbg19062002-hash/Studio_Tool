package ark.integration;

/** Lỗi do nhà cung cấp trả lời (không phải mất mạng). */
public interface ProviderError {
    /** Từ chối rõ ràng: chắc chắn chưa nhận việc, chưa tính tiền. */
    boolean refused();

    /** 4xx là từ chối, trừ 408 (hết giờ giữa chừng). 2xx không đọc được và 5xx thì có thể đã nhận. */
    static boolean refused(int status) {
        return status / 100 == 4 && status != 408;
    }
}
