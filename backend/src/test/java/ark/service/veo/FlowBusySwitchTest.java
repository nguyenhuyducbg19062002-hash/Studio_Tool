package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import ark.entity.VeoAccount;
import ark.repository.VeoAccountRepository;

/** Google Flow chặn tạm "gửi dồn dập": gửi lại trên tài khoản (cookie) khác + Chrome captcha (tab) khác, không chờ. */
class FlowBusySwitchTest {

    private static VeoAccount account(long id, String name) {
        VeoAccount a = new VeoAccount();
        a.setId(id);
        a.setName(name);
        return a;
    }

    @Test
    void throttledAccountIsSkippedWhileAnotherIsFresh() {
        AtomicLong now = new AtomicLong(1_000_000);
        FlowRpcGate gate = new FlowRpcGate(now::get, ms -> now.addAndGet(ms));
        VeoSettings settings = mock(VeoSettings.class);
        when(settings.threadsPerAccount()).thenReturn(20);
        when(settings.imageThreadsPerAccount()).thenReturn(50);
        VeoAccountPool pool = new VeoAccountPool(mock(VeoAccountRepository.class), settings, gate);
        VeoAccount a = account(1, "A"), b = account(2, "B");
        List<VeoAccount> list = List.of(a, b);

        // B đang bận hơn (3 clip) nhưng A vừa bị chặn → vẫn chọn B, gửi ngay
        for (int i = 0; i < 3; i++) pool.acquire(List.of(b));
        gate.refused(1L);
        assertTrue(pool.anyFresh(list, 1L));
        assertSame(b, pool.acquire(list));
        assertSame(b, pool.acquire(list, VeoAccountPool.Kind.IMAGE));

        // cả hai cùng bị chặn → chọn tài khoản hết nghỉ sớm nhất (A bị chặn trước)
        gate.refused(2L);
        assertFalse(pool.anyFresh(list, 1L));
        now.addAndGet(5_000);
        gate.refused(2L);
        assertSame(a, pool.acquire(list));

        // hết nghỉ → lại chia theo số clip đang chạy
        now.addAndGet(120_000);
        assertSame(a, pool.acquire(list));
    }

    @Test
    void captchaRotationSkipsRestingChrome() {
        FlowCaptchaService svc = new FlowCaptchaService(System.getProperty("java.io.tmpdir"), "https://flow.example", mock(VeoSettings.class));
        FlowCaptchaService.Worker w1 = svc.new Worker(0), w2 = svc.new Worker(1), w3 = svc.new Worker(2);
        List<FlowCaptchaService.Worker> ws = List.of(w1, w2, w3);
        long now = 10_000;
        w1.restUntil = now + 60_000; // Chrome #1 vừa cấp token bị chặn
        assertSame(w2, FlowCaptchaService.pick(ws, 0, now));
        assertSame(w2, FlowCaptchaService.pick(ws, 1, now));
        assertSame(w3, FlowCaptchaService.pick(ws, 2, now));
        // tất cả đang nghỉ → Chrome hết nghỉ sớm nhất
        w2.restUntil = now + 90_000;
        w3.restUntil = now + 30_000;
        assertSame(w3, FlowCaptchaService.pick(ws, 0, now));
        // hết nghỉ → chia lượt bình thường
        assertEquals(w1, FlowCaptchaService.pick(ws, 0, now + 61_000));
    }
}
