package ark.desktop;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Mở bản ở thư mục khác chỉ chuyển sang bản đã cài khi bản đã cài KHÔNG cũ hơn (Chạy thử bản zip mới không bị mở bản cũ). */
class DesktopLauncherRedirectTest {

    @Test
    void newerOrSameInstalledCopyWins() {
        assertTrue(DesktopLauncher.notOlder("2.1.5", "2026-12-14T02:30:00Z", "2.1.4", "2026-12-13T10:00:00Z"));
        assertTrue(DesktopLauncher.notOlder("2.1.5", "2026-12-14T02:30:00Z", "2.1.5", "2026-12-14T02:30:00Z"));
    }

    @Test
    void olderInstalledCopyDoesNotHijackNewerBuild() {
        assertFalse(DesktopLauncher.notOlder("2.1.4", "2026-12-13T10:00:00Z", "2.1.5", "2026-12-14T02:30:00Z"));
        // cùng số phiên bản, bản đã cài build trước (vd thư mục build-desktop vừa build lại)
        assertFalse(DesktopLauncher.notOlder("2.1.5", "2026-12-14T02:30:00Z", "2.1.5", "2026-12-14T09:00:00Z"));
        assertFalse(DesktopLauncher.notOlder(null, null, "2.1.5", "2026-12-14T09:00:00Z"));
        // cùng giây: "…08Z" (lẻ giây = 0) cũ hơn "…08.500Z" dù so chuỗi thì 'Z' > '.'
        assertFalse(DesktopLauncher.notOlder("2.1.5", "2026-12-14T08:30:08Z", "2.1.5", "2026-12-14T08:30:08.500Z"));
        assertTrue(DesktopLauncher.notOlder("2.1.5", "2026-12-14T08:30:08.500Z", "2.1.5", "2026-12-14T08:30:08Z"));
    }
}
