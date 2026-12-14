package ark.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** Mở app từ bản sao cũ (lối tắt cũ trỏ D:\…) phải nhận ra thư mục cài chính thức trong registry. */
class InstalledCopyRedirectTest {

    @Test
    void readsInstallLocationFromRegQueryOutput() {
        String out = "\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{08F58D08}_is1\r\n"
                + "    InstallLocation    REG_SZ    C:\\Users\\admin\\AppData\\Local\\Programs\\Studio Tool\\\r\n\r\n";
        assertEquals(Path.of("C:\\Users\\admin\\AppData\\Local\\Programs\\Studio Tool"),
                DesktopLauncher.parseRegValue(out, "InstallLocation"));
    }

    @Test
    void missingValueGivesNull() {
        assertNull(DesktopLauncher.parseRegValue("ERROR: The system was unable to find the specified registry key or value.",
                "InstallLocation"));
        assertNull(DesktopLauncher.parseRegValue("    InstallLocation    REG_SZ    \r\n", "InstallLocation"));
    }

    @Test
    void samePathIgnoresCaseAndTrailingDots() {
        assertTrue(DesktopLauncher.samePath(Path.of("C:\\Nope\\Studio Tool"), Path.of("c:\\nope\\studio tool\\.")));
    }
}
