package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class FlowRpcGateTest {
    private final AtomicLong clock = new AtomicLong(1_000_000);
    private final FlowRpcGate gate = new FlowRpcGate(clock::get, clock::addAndGet);

    @Test
    void videosOfOneAccountAreSpacedOneSecondApart() throws Exception {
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
    void cancelWhileCoolingDown() {
        gate.refused(1L);
        assertThrows(InterruptedException.class, () -> gate.beforeSend(1L, FlowRpcGate.Lane.VIDEO, () -> true, null));
    }
}
