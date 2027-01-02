package ark.service.access;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Dừng việc nền (và tắt app) mà không mất mã việc đã gửi: cổng đã đóng nên không gửi thêm; chờ các lượt đang gửi lưu xong mã, chờ
 * luồng đang theo dõi thoát ra, ghi trạng thái, rồi mới tắt. Lượt gửi quá giờ chờ thì clip còn dấu "đang gửi" trong DB, lần mở sau
 * báo người dùng kiểm tra chứ không tự gửi lại.
 */
@Slf4j
@Component
public class AppStopper {
    private final WorkGate gate;
    private final ObjectProvider<BackgroundWork> works;
    private final Runnable exit;
    private final Duration sendWait;
    private final Duration workWait;

    @Autowired
    public AppStopper(WorkGate gate, ObjectProvider<BackgroundWork> works, AppExit exit) {
        this(gate, works, exit::exit, Duration.ofSeconds(60), Duration.ofSeconds(15));
    }

    AppStopper(WorkGate gate, ObjectProvider<BackgroundWork> works, Runnable exit, Duration sendWait, Duration workWait) {
        this.gate = gate;
        this.works = works;
        this.exit = exit;
        this.sendWait = sendWait;
        this.workWait = workWait;
    }

    /** Dừng mọi việc nền, app vẫn mở. */
    public void stopWork(String reason) {
        run(reason, false);
    }

    /** Dừng mọi việc nền rồi tắt app và các tiến trình con. */
    public void shutDown(String reason) {
        LastClose.save(reason);
        run(reason, true);
    }

    /** Số việc nền đang chạy. */
    public int activeWork() {
        return works.orderedStream().mapToInt(BackgroundWork::activeWork).sum();
    }

    private void run(String reason, boolean andExit) {
        Thread t = new Thread(() -> {
            try {
                finishWork(reason);
            } catch (Exception e) {
                log.warn("Dừng việc nền: {}", e.toString());
            }
            if (andExit) exit.run();
        }, "access-stop");
        t.start();
    }

    /** Thoát app bình thường (đóng cửa sổ, cập nhật): cũng không được mất mã việc đang gửi, nhưng chờ ngắn hơn. */
    @EventListener(ContextClosedEvent.class)
    void onClose() throws InterruptedException {
        if (!gate.running()) return;
        gate.close();
        waitForWork(works.orderedStream().toList(), Duration.ofSeconds(20), Duration.ofSeconds(5));
    }

    void finishWork(String reason) throws InterruptedException {
        log.warn("Dừng việc nền: {}", reason);
        List<BackgroundWork> all = works.orderedStream().toList();
        waitForWork(all, sendWait, workWait);
        if (gate.running()) return; // vừa đăng nhập lại: việc chạy tiếp
        for (BackgroundWork w : all) quietly(() -> w.parked(reason));
    }

    private void waitForWork(List<BackgroundWork> all, Duration sends, Duration threads) throws InterruptedException {
        for (BackgroundWork w : all) quietly(w::halt);
        if (!gate.awaitSends(sends)) log.warn("Còn lượt gửi chưa trả lời sau {} giây", sends.toSeconds());
        long end = System.nanoTime() + threads.toNanos();
        while (System.nanoTime() < end && all.stream().anyMatch(w -> w.activeWork() > 0)) Thread.sleep(100);
    }

    private static void quietly(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            log.warn("Dừng việc nền: {}", e.toString());
        }
    }
}
