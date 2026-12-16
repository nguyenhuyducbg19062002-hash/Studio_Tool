package ark.service.veo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import org.springframework.stereotype.Component;

/**
 * Giãn cách lệnh gửi (tạo video / tạo ảnh / tải ảnh) của từng tài khoản Google Flow – theo accountRpcGate.js của Vidora.
 * <ul>
 * <li>Video và ảnh mỗi loại một làn: hai lệnh video của cùng tài khoản cách nhau ít nhất {@value #VIDEO_INTERVAL_MS} ms,
 * ảnh {@value #IMAGE_INTERVAL_MS} ms (bản 2.1.6 trở về trước 1 s / 0,3 s → mỗi tài khoản ~3 ảnh mỗi giây).</li>
 * <li>Google từ chối tạm (bận / dồn dập) → cả tài khoản nghỉ 10s, 20s, 40s rồi 60s nếu vẫn bị từ chối; gửi được thì về lại 10s.</li>
 * <li>Hết nghỉ: chỉ cho <b>một</b> lệnh "dò" đi trước; lệnh đó thành công mới mở lại cho các lệnh đang chờ. Trước đây hết nghỉ là
 * mọi luồng đang chờ cùng gửi, bị chặn lại ngay.</li>
 * <li>Hai tài khoản khác nhau cùng bị từ chối trong {@value #SHARED_WINDOW_MS} ms → coi như Google chặn theo IP / Chrome captcha
 * (các tài khoản dùng chung): mọi tài khoản cùng nghỉ, không "đổi tài khoản gửi ngay" làm cả dàn bị chặn theo.</li>
 * <li>UNUSUAL_ACTIVITY lặp {@value #SUSPECT_STRIKES} đợt trong {@value #SUSPECT_WINDOW_MS} ms mà không gửi được lệnh nào →
 * {@link #unusual} báo tài khoản bị Google nghi ngờ (không phải do gửi nhanh) để loại tạm, khỏi thử lại mãi
 * (15–16/12/2026: tài khoản ADMIN1 bị chặn cả khi chỉ còn 2 ảnh cách nhau vài phút, 152 ảnh lỗi không ảnh nào xong).</li>
 * </ul>
 */
@Component
public class FlowRpcGate {
    public enum Lane { VIDEO, IMAGE }

    static final long VIDEO_INTERVAL_MS = 2_000;
    static final long IMAGE_INTERVAL_MS = 1_000;
    static final long BASE_COOLDOWN_MS = 10_000;
    static final long MAX_COOLDOWN_MS = 60_000;
    /** Lệnh dò không báo kết quả (lỗi khác, bị dừng…) sau chừng này thì cho lệnh khác dò. */
    static final long PROBE_TIMEOUT_MS = 60_000;
    /** Hai tài khoản bị từ chối cách nhau không quá chừng này → nghỉ chung. */
    static final long SHARED_WINDOW_MS = 120_000;
    /** Số đợt UNUSUAL_ACTIVITY (các luồng cùng bị trong {@link #STRIKE_GAP_MS} tính một đợt) để coi tài khoản bị nghi ngờ. */
    static final int SUSPECT_STRIKES = 3;
    static final long SUSPECT_WINDOW_MS = 10 * 60_000;
    static final long STRIKE_GAP_MS = 5_000;
    private static final long SLEEP_STEP_MS = 500;

    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    private static final class State {
        final long[] nextAt = new long[Lane.values().length];
        long cooldownUntil;
        int failures;
        /** Đang có lệnh dò sau khi nghỉ (tới lúc này); 0 = không. */
        long probeUntil;
        int strikes;
        long firstStrike;
        long lastStrike;
    }

    private final Map<Long, State> states = new ConcurrentHashMap<>();
    private final LongSupplier now;
    private final Sleeper sleeper;
    /** Nghỉ chung mọi tài khoản (Google chặn theo IP / Chrome captcha). */
    private final Object shared = new Object();
    private long sharedUntil;
    private Long lastRefusedAccount;
    private long lastRefusedAt;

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

    private long sharedUntil() {
        synchronized (shared) {
            return sharedUntil;
        }
    }

    /**
     * Chờ tới lượt gửi của tài khoản (hết thời gian nghỉ + đủ khoảng cách với lệnh trước cùng làn; vừa nghỉ xong thì chờ lệnh dò).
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
            long common = sharedUntil();
            synchronized (s) {
                long t = now.getAsLong();
                long cool = Math.max(s.cooldownUntil, common);
                // vừa bị từ chối và đã hết nghỉ: một lệnh dò đi trước, các lệnh khác chờ nó thành công
                boolean probing = s.failures > 0 && s.probeUntil > t;
                long ready = Math.max(s.nextAt[i], cool);
                if (ready <= t && !probing) {
                    s.nextAt[i] = t + interval(lane);
                    if (s.failures > 0) s.probeUntil = t + PROBE_TIMEOUT_MS;
                    return;
                }
                wait = ready > t ? ready - t : SLEEP_STEP_MS;
                cooling = cool > t;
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
        long t = now.getAsLong();
        long delay;
        synchronized (s) {
            s.probeUntil = 0;
            if (s.cooldownUntil > t) return s.cooldownUntil - t; // nhiều luồng cùng bị từ chối → chỉ tính một lần
            s.failures = Math.min(s.failures + 1, 4);
            delay = Math.min(MAX_COOLDOWN_MS, BASE_COOLDOWN_MS << (s.failures - 1));
            s.cooldownUntil = t + delay;
        }
        synchronized (shared) {
            if (lastRefusedAccount != null && !lastRefusedAccount.equals(accountId) && t - lastRefusedAt <= SHARED_WINDOW_MS) {
                sharedUntil = Math.max(sharedUntil, t + delay);
            }
            lastRefusedAccount = accountId;
            lastRefusedAt = t;
        }
        return delay;
    }

    /**
     * Google báo UNUSUAL_ACTIVITY cho tài khoản (gọi sau {@link #refused}). Các luồng bị cùng lúc tính một đợt.
     *
     * @return true = {@value #SUSPECT_STRIKES} đợt trong {@value #SUSPECT_WINDOW_MS} ms không xen lệnh nào thành công: tài khoản bị
     *         Google nghi ngờ, nên loại tạm thay vì nghỉ rồi thử lại
     */
    public boolean unusual(Long accountId) {
        State s = state(accountId);
        synchronized (s) {
            long t = now.getAsLong();
            if (s.strikes > 0 && t - s.lastStrike < STRIKE_GAP_MS) return s.strikes >= SUSPECT_STRIKES;
            if (s.strikes == 0 || t - s.firstStrike > SUSPECT_WINDOW_MS) {
                s.strikes = 0;
                s.firstStrike = t;
            }
            s.strikes++;
            s.lastStrike = t;
            return s.strikes >= SUSPECT_STRIKES;
        }
    }

    /** Gửi thành công: lần bị từ chối sau lại nghỉ từ 10s, bỏ đếm UNUSUAL_ACTIVITY, mở lại cho các lệnh đang chờ lệnh dò. */
    public void succeeded(Long accountId) {
        State s = state(accountId);
        synchronized (s) {
            if (s.cooldownUntil <= now.getAsLong()) s.failures = 0;
            s.probeUntil = 0;
            s.strikes = 0;
        }
    }

    /** Bỏ hết trạng thái nghỉ / đếm lỗi của tài khoản (tài khoản được dùng lại sau khi loại tạm). */
    public void reset(Long accountId) {
        states.remove(accountId);
    }

    /** Số ms tài khoản còn phải nghỉ (0 = gửi được), kể cả nghỉ chung mọi tài khoản. */
    public long cooldownLeft(Long accountId) {
        long t = now.getAsLong();
        long common = Math.max(0, sharedUntil() - t);
        State s = states.get(accountId);
        if (s == null) return common;
        synchronized (s) {
            return Math.max(common, Math.max(0, s.cooldownUntil - t));
        }
    }
}
