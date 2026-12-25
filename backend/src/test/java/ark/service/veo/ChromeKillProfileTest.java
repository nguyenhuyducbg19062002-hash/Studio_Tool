package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** 25/12/2026: mở Chrome hồ sơ muse-chrome không được tắt Chrome của muse-chrome-5. */
class ChromeKillProfileTest {
    @Test
    void matchesOnlyExactProfile() {
        Path p = Path.of("C:\\Users\\admin\\.studio-tool\\muse-chrome");
        Pattern re = ChromeLauncher.profilePattern(p);
        assertTrue(re.matcher("chrome.exe --user-data-dir=C:\\Users\\admin\\.studio-tool\\muse-chrome --profile-directory=Default").find());
        assertTrue(re.matcher("chrome.exe \"--user-data-dir=C:\\Users\\admin\\.studio-tool\\muse-chrome\" --x").find());
        assertTrue(re.matcher("chrome.exe --user-data-dir=\"C:\\Users\\admin\\.studio-tool\\muse-chrome\" --x").find());
        assertTrue(re.matcher("chrome.exe --user-data-dir=C:\\Users\\admin\\.studio-tool\\muse-chrome").find());
        assertFalse(re.matcher("chrome.exe --user-data-dir=C:\\Users\\admin\\.studio-tool\\muse-chrome-5 --x").find());
        assertFalse(re.matcher("chrome.exe --user-data-dir=C:\\Users\\admin\\.studio-tool\\muse-chrome-4.cu-19-12 --x").find());
        Pattern veo1 = ChromeLauncher.profilePattern(Path.of("C:\\veo\\chrome-accounts\\1"));
        assertFalse(veo1.matcher("--user-data-dir=C:\\veo\\chrome-accounts\\12 --x").find());
        assertTrue(veo1.matcher("--user-data-dir=C:\\veo\\chrome-accounts\\1 --x").find());
    }
}
