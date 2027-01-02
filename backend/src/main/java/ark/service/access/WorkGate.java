package ark.service.access;

import java.time.Duration;
import java.util.concurrent.Callable;

import org.springframework.stereotype.Component;

/**
 * Cổng cho mọi việc nền (02/01/2027): hàng chờ chỉ được lấy việc khi phiên dùng app còn hiệu lực. Mở app mà chưa đăng nhập thì cổng
 * đóng. {@link AccessGuard} là nơi duy nhất đổi trạng thái khi chạy thật.
 */
@Component
public class WorkGate {
    /** Việc bị dừng theo luật mất quyền / mất mạng: không phải lỗi, không trừ lần thử, mã việc đã có thì giữ nguyên. */
    public static final class Stopped extends InterruptedException {
        public Stopped() {
            super("App đã dừng việc nền");
        }
    }

    private enum Mode { CLOSED, OPEN, DRAINING }

    private Mode mode = Mode.CLOSED;
    private int sending;
    /** Luồng này đang ở trong {@link #send}: không cắt ngang, phải giữ được mã việc. */
    private final ThreadLocal<Boolean> inSend = new ThreadLocal<>();

    /** Còn quyền: chạy bình thường. */
    public synchronized void open() {
        mode = Mode.OPEN;
    }

    /** Vừa mất quyền: hàng chờ đã có vẫn chạy, không tự thêm việc mới. */
    public synchronized void drain() {
        if (mode == Mode.OPEN) mode = Mode.DRAINING;
    }

    public synchronized void close() {
        mode = Mode.CLOSED;
    }

    /** Được lấy việc đang chờ ra chạy. */
    public synchronized boolean running() {
        return mode != Mode.CLOSED;
    }

    /** Được tự tạo việc mới (tự chạy tiếp dự án, tự nâng 4K…). */
    public synchronized boolean acceptsNew() {
        return mode == Mode.OPEN;
    }

    /** Gọi trong vòng chờ: cổng đã đóng thì thoát ra, việc giữ nguyên mã để lần sau theo dõi tiếp. */
    public void check() throws Stopped {
        if (inSend.get() == null && !running()) throw new Stopped();
    }

    /** {@link #check} cho chỗ chỉ nhận Consumer / Runnable (không khai báo được lỗi kiểm tra). */
    public void checkQuiet() {
        if (inSend.get() == null && !running()) WorkGate.<RuntimeException>sneak(new Stopped());
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void sneak(Throwable t) throws E {
        throw (E) t;
    }

    /**
     * Bọc đúng đoạn gửi việc tốn tiền tới lúc lưu xong mã việc. Cổng đóng thì không gửi; đã vào đoạn này thì lúc tắt app phải chờ nó
     * xong ({@link #awaitSends}) để không mất mã.
     */
    public <T> T send(Callable<T> work) throws Exception {
        if (inSend.get() != null) return work.call();
        synchronized (this) {
            check();
            sending++;
        }
        inSend.set(true);
        try {
            return work.call();
        } finally {
            inSend.remove();
            synchronized (this) {
                sending--;
                notifyAll();
            }
        }
    }

    /** @return false nếu hết giờ mà vẫn còn lượt gửi dở */
    public synchronized boolean awaitSends(Duration max) throws InterruptedException {
        long end = System.nanoTime() + max.toNanos();
        while (sending > 0) {
            long left = (end - System.nanoTime()) / 1_000_000;
            if (left <= 0) return false;
            wait(left);
        }
        return true;
    }
}
