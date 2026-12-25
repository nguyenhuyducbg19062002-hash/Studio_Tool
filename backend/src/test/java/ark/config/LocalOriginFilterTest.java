package ark.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 25/12/2026: chỉ cho lệnh thay đổi dữ liệu từ chính máy này. */
class LocalOriginFilterTest {
    @Test
    void onlyLocalOrigins() {
        assertTrue(LocalOriginFilter.allowed(null));
        assertTrue(LocalOriginFilter.allowed("http://127.0.0.1:18090"));
        assertTrue(LocalOriginFilter.allowed("http://localhost:5173"));
        assertTrue(LocalOriginFilter.allowed("http://[::1]:18090"));
        assertFalse(LocalOriginFilter.allowed("https://evil.example.com"));
        assertFalse(LocalOriginFilter.allowed("http://127.0.0.1.evil.com"));
        assertFalse(LocalOriginFilter.allowed("null"));
    }
}
