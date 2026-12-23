package ark.integration.oneroute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Đọc lỗi 1Route: hết số dư (403 INSUFFICIENT_BALANCE), chặn nội dung, 429 kèm Retry-After. */
class OneRouteClientTest {
    @Test
    void readsErrors() {
        OneRouteException bal = OneRouteClient.error(403, "{\"error\":{\"message\":\"Insufficient account balance\",\"code\":\"INSUFFICIENT_BALANCE\"}}", null);
        assertTrue(bal.quota());
        assertEquals("INSUFFICIENT_BALANCE", bal.code());
        OneRouteException mod = OneRouteClient.error(400, "{\"error\":{\"message\":\"blocked\",\"code\":\"moderation_blocked\",\"type\":\"invalid_request_error\"}}", null);
        assertTrue(mod.moderation());
        assertFalse(mod.quota());
        OneRouteException busy = OneRouteClient.error(429, "No available image quota. Please try again later.", "12");
        assertEquals(12, busy.retryAfterSeconds());
        assertEquals(429, busy.status());
    }
}
