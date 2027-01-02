package ark.testing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class KeepOffRealDataTest {
    @Test
    void testsNeverSeeTheRealHome() {
        String real = System.getenv("USERPROFILE") != null ? System.getenv("USERPROFILE") : System.getenv("HOME");
        assertNotEquals(Path.of(real), Path.of(System.getProperty("user.home")));
        assertFalse(ark.desktop.DesktopLauncher.home().startsWith(Path.of(real, ".studio-tool")));
        assertTrue(ark.service.LicenseClient.defaultStore("studio-tool").startsWith(Path.of("target").toAbsolutePath()));
        assertEquals("false", System.getProperty("ark.upscale.auto-install"));
    }
}
