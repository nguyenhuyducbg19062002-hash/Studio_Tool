package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Ghép cookie Chrome thành header Cookie cho Flow. */
class VeoLoginServiceTest {
    static Map<String, Object> c(String name, String value, String domain) {
        return Map.of("name", name, "value", value, "domain", domain);
    }

    @Test
    void picksGoogleCookiesOnlyWhenLoggedIn() {
        assertNull(VeoLoginService.cookieHeader(List.of(c("NID", "1", ".google.com"))));
        assertEquals("SID=s; __Secure-1PSID=p; flow=f", VeoLoginService.cookieHeader(List.of(
                c("SID", "s", ".google.com"), c("__Secure-1PSID", "p", ".google.com"), c("flow", "f", "flow.google.com"),
                c("other", "x", ".youtube.com"), c("acc", "y", "accounts.google.com"))));
    }
}
