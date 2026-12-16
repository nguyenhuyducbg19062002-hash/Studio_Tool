package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class FlowRpcGateTest {
    private final AtomicLong clock = new AtomicLong(1_000_000);
    private final FlowRpcGate gate = new FlowRpcGate(clock::get, clock::addAndGet);

    @Test
    void videosOfOneAccountAreSpacedApart() throws Exception {
        long t0 = clock.get();
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, null);
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, null);
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, null);
        assertEquals(2 * FlowRpcGate.VIDEO_INTERVAL_MS, clock.get() - t0);
    }

    @Test
    void accountsAndLanesDoNotWaitForEachOther() throws Exception {
        long t0 = clock.get();
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, null);
        gate.beforeSend(2L, FlowRpcGate.Lane.VIDEO, null, null);
        gate.beforeSend(1L, FlowRpcGate.Lane.IMAGE, null, null);
        assertEquals(0, clock.get() - t0);
    }

    @Test
    void refusalPausesAccountWithBackoffAndCountsOncePerCooldown() throws Exception {
        assertEquals(10_000, gate.refused(1L));
        clock.addAndGet(4_000);
        assertEquals(6_000, gate.refused(1L)); // luồng khác cùng bị từ chối trong lúc nghỉ → không tăng
        long[] told = {0};
        long t0 = clock.get();
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, s -> told[0] = s);
        assertEquals(6_000, clock.get() - t0);
        assertEquals(6, told[0]);
        assertEquals(20_000, gate.refused(1L));
        clock.addAndGet(20_000);
        assertEquals(40_000, gate.refused(1L));
        clock.addAndGet(40_000);
        assertEquals(60_000, gate.refused(1L));
        clock.addAndGet(60_000);
        assertEquals(60_000, gate.refused(1L));
        clock.addAndGet(60_000);
        gate.succeeded(1L);
        assertEquals(10_000, gate.refused(1L));
    }

    @Test
    void afterCooldownOnlyOneProbeUntilItSucceeds() throws Exception {
        gate.refused(1L);
        clock.addAndGet(10_000);
        gate.beforeSend(1L, FlowRpcGate.Lane.IMAGE, null, null); // lệnh dò
        long t0 = clock.get();
        // lệnh thứ hai phải chờ: lệnh dò chưa báo kết quả → chờ tới hết hạn dò
        gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, null, null);
        assertEquals(FlowRpcGate.PROBE_TIMEOUT_MS, clock.get() - t0);
        gate.succeeded(1L);
        t0 = clock.get();
        gate.beforeSend(1L, FlowRpcGate.Lane.IMAGE, null, null); // dò xong → gửi bình thường, không chờ
        assertEquals(0, clock.get() - t0);
    }

    @Test
    void refusalOfTwoAccountsPausesEveryAccount() {
        gate.refused(1L);
        assertEquals(0, gate.cooldownLeft(3L));
        clock.addAndGet(30_000);
        gate.refused(2L); // tài khoản khác cũng bị chặn trong 2 phút → chặn theo IP / Chrome captcha
        assertEquals(FlowRpcGate.BASE_COOLDOWN_MS, gate.cooldownLeft(3L));
        clock.addAndGet(FlowRpcGate.BASE_COOLDOWN_MS);
        assertEquals(0, gate.cooldownLeft(3L));
    }

    @Test
    void repeatedUnusualActivityMarksAccountSuspected() {
        assertFalse(gate.unusual(1L));
        assertFalse(gate.unusual(1L)); // luồng khác cùng đợt → không tính thêm
        clock.addAndGet(90_000);
        assertFalse(gate.unusual(1L));
        clock.addAndGet(150_000);
        assertTrue(gate.unusual(1L));
        gate.succeeded(1L); // gửi được → đếm lại
        clock.addAndGet(60_000);
        assertFalse(gate.unusual(1L));
        // các đợt cách nhau quá 10 phút không cộng dồn
        clock.addAndGet(FlowRpcGate.SUSPECT_WINDOW_MS + 1);
        assertFalse(gate.unusual(1L));
        clock.addAndGet(60_000);
        assertFalse(gate.unusual(1L));
    }

    @Test
    void cancelWhileCoolingDown() {
        gate.refused(1L);
        assertThrows(InterruptedException.class, () -> gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, () -> true, null));
    }
}
