package ark.service.access;

/** Máy có mạng không? false = máy chủ quản lý VÀ mọi điểm dò độc lập đều không tới được. */
@FunctionalInterface
public interface NetworkProbe {
    boolean online();
}
