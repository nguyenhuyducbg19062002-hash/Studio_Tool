package ark.service.access;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ark.controller.LicenseController;
import ark.service.LicenseService;

/** Đăng nhập lại đúng lúc hết giờ: app đã bắt đầu tắt thì nói rõ, không cho vào rồi tắt ngang. */
class ClosingAppTest {
    @Test
    void signingInWhileTheAppIsClosingIsRefused() {
        LicenseService license = mock(LicenseService.class);
        long[] now = {0};
        AccessGuard guard = new AccessGuard(license, () -> true, new WorkGate(), mock(AppStopper.class), AccessGuard.GRACE, () -> now[0]);
        when(license.allowedCached()).thenReturn(true);
        guard.tick();
        when(license.allowedCached()).thenReturn(false);
        for (int i = 0; i < 301; i++) {
            now[0] += 1000;
            guard.tick();
        }
        when(license.login(any(), any())).thenReturn(new HashMap<>(Map.of("allowed", true)));
        when(license.status(false)).thenReturn(new HashMap<>(Map.of("allowed", true)));
        LicenseController c = new LicenseController(license, guard);
        Map<String, Object> r = c.login(Map.of("username", "a", "password", "b"));
        assertEquals(false, r.get("allowed"));
        assertTrue(String.valueOf(r.get("error")).contains("đang lưu và tắt"));
        assertEquals(false, c.status(false).get("allowed"));
        verify(license, never()).login(any(), any());
    }
}
