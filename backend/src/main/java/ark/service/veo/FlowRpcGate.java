package ark.service.veo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import org.springframework.stereotype.Component;

/**
 * Giãn cách lệnh gửi (tạo video / tạo ảnh / tải ảnh) của từng tài khoản Google Flow – theo accountRpcGate.js của Vidora.
 * <ul>
 * <li>Video và ảnh mỗi loại một làn: hai lệnh video của cùng tài khoản cách nhau ít nhất 1 giây, ảnh 300 ms
 * (trước đây 20 luồng gửi cùng một lúc → Google báo UNUSUAL_ACTIVITY "gửi quá dồn dập").</li>
 * <li>Google từ chối tạm (bận / dồn dập) → cả tài khoản nghỉ 10s, 20s, 40s rồi 60s nếu vẫn bị từ chối; gửi được thì về lại 10s.</li>
 * </ul>
 */
@Component
public class FlowRpcGate {
    public enum Lane { VIDEO, IMAGE }

    static final long VIDEO_INTERVAL_MS = 1_000;
    static final long IMAGE_INTERVAL_MS = 300;
    static final long BASE_COOLDOWN_MS = 10_000;
    static final long MAX_COOLDOWN_MS = 60_000;
    private static final long SLEEP_STEP_MS = 500;

    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    private static final class State {
        final long[] nextAt = new long[Lane.values().length];
        long cooldownUntil;
        int failures;
    }

    private final Map<Long, State> states = new ConcurrentHashMap<>();
    private final LongSupplier now;
    private final Sleeper sleeper;

    public FlowRpcGate() {
        this(System::currentTimeMillis, Thread::sleep);
    }

    FlowRpcGate(LongSupplier now, Sleeper sleeper) {
        this.now = now;
        this.sleeper = sleeper;
    }

    private State state(Long accountId) {
        return states.computeIfAbsent(accountId, k -> new State());
    }

    private static long interval(Lane lane) {
        return lane == Lane.IMAGE ? IMAGE_INTERVAL_MS : VIDEO_INTERVAL_MS;
    }

    /**
     * Chờ tới lượt gửi của tài khoản (hết thời gian nghỉ + đủ khoảng cách với lệnh trước cùng làn).
     *
     * @param waiting báo đang chờ bao nhiêu giây (null = không báo)
     * @throws InterruptedException người dùng dừng clip trong lúc chờ
     */
    public void beforeSend(Long accountId, Lane lane, BooleanSupplier cancelled, java.util.function.LongConsumer waiting)
            throws InterruptedException {
        State s = state(accountId);
        int i = lane.ordinal();
        boolean told = false;
        while (true) {
            long wait;
            boolean cooling;
            synchronized (s) {
                long t = now.getAsLong();
                long ready = Math.max(s.nextAt[i], s.cooldownUntil);
                if (ready <= t) {
                    s.nextAt[i] = t + interval(lane);
                    return;
                }
                wait = ready - t;
                cooling = s.cooldownUntil > t;
            }
            if (cancelled != null && cancelled.getAsBoolean()) throw new InterruptedException("cancel");
            if (cooling && !told && waiting != null) {
                waiting.accept((wait + 999) / 1000);
                told = true;
            }
            sleeper.sleep(Math.min(wait, SLEEP_STEP_MS));
        }
    }

    /** Google từ chối tạm: tài khoản nghỉ (10s → 20s → 40s → 60s). Trả về số ms còn phải nghỉ. */
    public long refused(Long accountId) {
        State s = state(accountId);
        synchronized (s) {
            long t = now.getAsLong();
            if (s.cooldownUntil > t) return s.cooldownUntil - t; // nhiều luồng cùng bị từ chối → chỉ tính một lần
            s.failures = Math.min(s.failures + 1, 4);
            long delay = Math.min(MAX_COOLDOWN_MS, BASE_COOLDOWN_MS << (s.failures - 1));
            s.cooldownUntil = t + delay;
            return delay;
        }
    }

    /** Gửi thành công: lần bị từ chối sau lại nghỉ từ 10s. */
    public void succeeded(Long accountId) {
        State s = state(accountId);
        synchronized (s) {
            if (s.cooldownUntil <= now.getAsLong()) s.failures = 0;
        }
    }

    /** Số ms tài khoản còn phải nghỉ (0 = gửi được). */
    public long cooldownLeft(Long accountId) {
        State s = states.get(accountId);
        if (s == null) return 0;
        synchronized (s) {
            return Math.max(0, s.cooldownUntil - now.getAsLong());
        }
    }
}
