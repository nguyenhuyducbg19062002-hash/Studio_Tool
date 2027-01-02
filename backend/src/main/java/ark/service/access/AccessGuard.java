package ark.service.access;

import java.time.Duration;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import ark.service.LicenseService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Luật mất quyền / mất mạng (chủ dự án chốt 02/01/2027), chạy bằng luồng riêng của backend, không cần giao diện mở:
 * <ul>
 * <li>bị thu quyền: khóa API ngay (LicenseGateFilter), hàng chờ chạy thêm tối đa {@link #GRACE} rồi dừng việc và tắt app;</li>
 * <li>mất mạng liên tục {@link #GRACE}: cũng vậy, trong lúc đếm giao diện vẫn dùng được; có mạng lại thì hủy đếm. Chỉ máy chủ quản
 * lý hỏng thì không phải mất mạng ({@link NetworkProbe}), giấy phép offline vẫn dùng;</li>
 * <li>tự đăng xuất: hàng chờ chạy thêm tối đa {@link #GRACE} rồi dừng, app ở lại màn đăng nhập;</li>
 * <li>đăng nhập lại kịp thì hủy đếm; lần chạy này chưa từng có quyền thì không đếm.</li>
 * </ul>
 */
@Slf4j
@Component
public class AccessGuard {
    /** Thời gian việc nền được chạy thêm – hằng số duy nhất của cả luật. */
    public static final Duration GRACE = Duration.ofMinutes(5);

    static final long TICK_MS = 1_000;
    /** Hai nhịp cách nhau xa hơn mức này là máy vừa ngủ: chỉ tính bấy nhiêu, không tính giờ ngủ. */
    static final long MAX_STEP_MS = 5_000;
    private static final long PROBE_MS = 10_000;
    /** Đang mất mạng thì dò dày hơn: có mạng lại sát giờ vẫn kịp hủy đếm. */
    private static final long PROBE_OFFLINE_MS = 2_000;
    /** Hỏi lại máy chủ quản lý: thu quyền có hiệu lực trong vòng một nhịp này. */
    private static final long CHECK_MS = 2 * 60_000;

    public enum Cause { REVOKED, LOGGED_OUT, OFFLINE }

    /** Đang đếm giờ: lý do, số giây còn lại, hết giờ thì có tắt app không (đăng xuất thì không). */
    public record Countdown(Cause cause, String reason, long secondsLeft, boolean closesApp) {}

    private final LicenseService license;
    private final NetworkProbe probe;
    private final WorkGate gate;
    private final AppStopper stopper;
    private final LongSupplier clockMs;
    private final long graceMs;

    @Value("${app.access.guard:true}")
    private boolean autoStart = true;

    private volatile boolean online = true;
    private volatile boolean closed;
    private boolean everGranted;
    private Cause lost;
    private long lostMs;
    private long offlineMs;
    private boolean workStopped;
    private boolean closing;
    private long lastTick;

    @Autowired
    public AccessGuard(LicenseService license, NetworkProbe probe, WorkGate gate, AppStopper stopper) {
        this(license, probe, gate, stopper, GRACE, () -> System.nanoTime() / 1_000_000);
    }

    AccessGuard(LicenseService license, NetworkProbe probe, WorkGate gate, AppStopper stopper, Duration grace, LongSupplier clockMs) {
        this.license = license;
        this.probe = probe;
        this.gate = gate;
        this.stopper = stopper;
        this.graceMs = grace.toMillis();
        this.clockMs = clockMs;
        this.lastTick = clockMs.getAsLong();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!autoStart) return;
        loop("access-guard", () -> TICK_MS, this::tick);
        loop("access-network", () -> online ? PROBE_MS : PROBE_OFFLINE_MS, this::probeNetwork);
        loop("access-license", () -> CHECK_MS, license::recheck);
    }

    private void loop(String name, LongSupplier everyMs, Runnable body) {
        Thread t = new Thread(() -> {
            while (!closed) {
                try {
                    body.run();
                } catch (Throwable e) { // luồng này chết là luật không còn được canh
                    log.warn("{}: {}", name, e.toString());
                }
                try {
                    Thread.sleep(everyMs.getAsLong());
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, name);
        t.setDaemon(true);
        t.start();
    }

    @PreDestroy
    void stop() {
        closed = true;
    }

    /** Dò mạng; vừa có mạng lại thì hỏi máy chủ quản lý ngay. */
    void probeNetwork() {
        if (!watching()) return;
        boolean now = probe.online();
        boolean back = now && !online;
        online = now;
        if (back) license.recheck();
    }

    private synchronized boolean watching() {
        return everGranted && lost != Cause.LOGGED_OUT;
    }

    /** Một nhịp đếm. */
    synchronized void tick() {
        long now = clockMs.getAsLong();
        long step = Math.max(0, Math.min(now - lastTick, MAX_STEP_MS));
        lastTick = now;
        if (closing) return;

        if (license.allowedCached()) {
            if (!everGranted || lost != null) {
                if (lost != null) log.info("Đã có quyền lại – việc nền chạy tiếp");
                gate.open();
            }
            everGranted = true;
            lost = null;
            lostMs = 0;
            workStopped = false;
        } else if (everGranted && lost == null) {
            lost = license.loggedOut() ? Cause.LOGGED_OUT : Cause.REVOKED;
            lostMs = 0;
            gate.drain();
            log.warn("Mất quyền dùng app ({}): {} – việc nền chạy thêm tối đa {} giây", lost, license.message(), graceMs / 1000);
        } else if (lost != null) {
            lostMs += step;
        }

        if (!everGranted || lost == Cause.LOGGED_OUT || online) {
            offlineMs = 0;
        } else {
            if (offlineMs == 0) log.warn("Mất mạng – quá {} giây liên tục thì app dừng việc và tắt", graceMs / 1000);
            offlineMs += step;
        }

        boolean lostOver = lost != null && lostMs >= graceMs;
        if (lost == Cause.LOGGED_OUT) {
            if (lostOver && !workStopped) {
                workStopped = true;
                gate.close();
                stopper.stopWork("Đã đăng xuất quá " + minutes() + " – đăng nhập lại rồi bấm Chạy để tiếp tục");
            }
        } else if (lostOver || offlineMs >= graceMs) {
            closing = true;
            gate.close();
            stopper.shutDown(lostOver ? "Mất quyền dùng app quá " + minutes() + " – mở lại app, đăng nhập rồi bấm Chạy để tiếp tục"
                    : "Mất mạng quá " + minutes() + " nên app đã tự tắt – bấm Chạy để tiếp tục");
        }
    }

    public int activeWork() {
        return stopper.activeWork();
    }

    /** Đã hết giờ, app đang lưu rồi tắt: không nhận đăng nhập nữa. */
    public synchronized boolean closing() {
        return closing;
    }

    private String minutes() {
        return graceMs >= 60_000 ? graceMs / 60_000 + " phút" : graceMs / 1000 + " giây";
    }

    /** Việc đang đếm (sắp hết giờ nhất) cho giao diện; null = bình thường. */
    public synchronized Countdown countdown() {
        boolean byLoss = lost != null && !workStopped && (offlineMs == 0 || lostMs >= offlineMs);
        if (!byLoss && offlineMs == 0) return null;
        long used = byLoss ? lostMs : offlineMs;
        long left = Math.max(0, (graceMs - used + 999) / 1000);
        return new Countdown(byLoss ? lost : Cause.OFFLINE, byLoss ? license.message() : "Mất kết nối mạng", left, lost != Cause.LOGGED_OUT);
    }
}
