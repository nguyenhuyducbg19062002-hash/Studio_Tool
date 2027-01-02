package ark.service.access;

/** Một bộ chạy việc nền mà {@link AppStopper} phải dừng gọn khi hết giờ mất quyền / mất mạng. */
public interface BackgroundWork {
    /** Số việc đang chạy trong tiến trình. */
    int activeWork();

    /** Cổng vừa đóng: ra hiệu cho việc đang chạy dừng (vòng chờ tự thấy {@link WorkGate#check()} thì không cần làm gì). */
    default void halt() {}

    /** Việc đã dừng hết: ghi trạng thái để người dùng thấy lý do và chạy tiếp được. */
    default void parked(String reason) {}
}
