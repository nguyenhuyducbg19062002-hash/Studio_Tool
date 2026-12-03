package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** TOTP theo RFC 6238 (khoá "12345678901234567890" = base32 GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ, SHA1, 6 số). */
class TotpTest {
    @Test
    void rfc6238Vectors() {
        String key = "GEZDGNBVGY3TQOJQ GEZDGNBVGY3TQOJQ";
        assertEquals("287082", Totp.at(key, 59 / 30));
        assertEquals("081804", Totp.at(key, 1111111109L / 30));
        assertEquals("005924", Totp.at(key, 1234567890L / 30));
        assertNull(Totp.now(""));
        assertNull(Totp.now("không-phải-base32!"));
    }
}
