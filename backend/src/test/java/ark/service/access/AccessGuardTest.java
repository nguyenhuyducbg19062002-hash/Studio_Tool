package ark.service.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ark.service.LicenseService;

/** Luật mất quyền / mất mạng (02/01/2027) với đồng hồ và phép dò mạng giả: không chờ thật, không gọi mạng. */
class AccessGuardTest {
    final LicenseService license = mock(LicenseService.class);
    final AppStopper stopper = mock(AppStopper.class);
    final WorkGate gate = new WorkGate();
    long now = 1_000_000;
    boolean network = true;
    AccessGuard guard;

    @BeforeEach
    void start() {
        guard = new AccessGuard(license, () -> network, gate, stopper, AccessGuard.GRACE, () -> now);
        when(license.message()).thenReturn("Tài khoản đã bị khóa.");
    }

    void allowed(boolean yes) {
        when(license.allowedCached()).thenReturn(yes);
        guard.tick();
    }

    void seconds(int n) {
        for (int i = 0; i < n; i++) {
            now += 1000;
            guard.tick();
        }
    }

    void network(boolean up) {
        network = up;
        guard.probeNetwork();
    }

    @Test
    void graceIsFiveMinutes() {
        assertEquals(5, AccessGuard.GRACE.toMinutes());
    }

    @Test
    void neverGrantedMeansNoCountingAndNoWork() {
        network(false);
        allowed(false);
        seconds(3600);
        assertNull(guard.countdown());
        assertFalse(gate.running());
        verify(stopper, never()).shutDown(anyString());
    }

    @Test
    void revokedKeepsQueuedWorkForFiveMinutesThenShutsDown() {
        allowed(true);
        assertTrue(gate.acceptsNew());
        allowed(false);
        assertTrue(gate.running());
        assertFalse(gate.acceptsNew());
        assertEquals(new AccessGuard.Countdown(AccessGuard.Cause.REVOKED, "Tài khoản đã bị khóa.", 300, true), guard.countdown());
        seconds(299);
        verify(stopper, never()).shutDown(anyString());
        assertEquals(1, guard.countdown().secondsLeft());
        seconds(10);
        assertFalse(gate.running());
        verify(stopper, times(1)).shutDown(contains("Mất quyền"));
    }

    @Test
    void signingBackInTimeCancelsTheCountdown() {
        allowed(true);
        allowed(false);
        seconds(290);
        allowed(true);
        assertNull(guard.countdown());
        assertTrue(gate.acceptsNew());
        seconds(600);
        allowed(false);
        seconds(290); // đếm lại từ đầu, không cộng dồn lần trước
        verify(stopper, never()).shutDown(anyString());
    }

    @Test
    void offlineFiveMinutesShutsDownWhileTheAppStaysUsable() {
        allowed(true);
        network(false);
        seconds(299);
        assertTrue(gate.acceptsNew());
        assertEquals(AccessGuard.Cause.OFFLINE, guard.countdown().cause());
        verify(stopper, never()).shutDown(anyString());
        seconds(1);
        verify(stopper).shutDown(contains("Mất mạng"));
        assertFalse(gate.running());
    }

    @Test
    void networkBackInTimeCancelsAndAsksTheServerAtOnce() {
        allowed(true);
        network(false);
        seconds(280);
        network(true);
        verify(license).recheck();
        seconds(1);
        assertNull(guard.countdown());
        network(false);
        seconds(280);
        verify(stopper, never()).shutDown(anyString());
    }

    @Test
    void onlyTheLicenseServerDownIsNotOffline() {
        allowed(true); // giấy phép offline vẫn cho dùng, phép dò thấy nơi khác còn tới được
        network(true);
        seconds(3 * 3600);
        assertNull(guard.countdown());
        assertTrue(gate.acceptsNew());
    }

    @Test
    void sleepingIsNotCounted() {
        allowed(true);
        network(false);
        seconds(100);
        now += 8 * 3_600_000L; // ngủ 8 tiếng
        guard.tick();
        verify(stopper, never()).shutDown(anyString());
        assertEquals(195, guard.countdown().secondsLeft());
        allowed(false);
        now += 8 * 3_600_000L;
        guard.tick();
        verify(stopper, never()).shutDown(anyString());
    }

    @Test
    void logoutStopsWorkAfterFiveMinutesButKeepsTheAppOpen() {
        allowed(true);
        when(license.loggedOut()).thenReturn(true);
        allowed(false);
        network(false); // đăng xuất rồi thì mất mạng cũng không tắt app
        assertFalse(guard.countdown().closesApp());
        assertTrue(gate.running());
        seconds(3600);
        verify(stopper, times(1)).stopWork(anyString());
        verify(stopper, never()).shutDown(anyString());
        assertFalse(gate.running());
        assertNull(guard.countdown());
        allowed(true);
        assertTrue(gate.acceptsNew());
    }

    @Test
    void offlineStillCountsWhileRevoked() {
        allowed(true);
        network(false);
        seconds(200);
        allowed(false); // giấy phép offline hết hạn giữa lúc mất mạng
        seconds(100);
        verify(stopper).shutDown(contains("Mất mạng"));
    }
}
