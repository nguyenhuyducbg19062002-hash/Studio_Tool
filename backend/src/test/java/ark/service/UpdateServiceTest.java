package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class UpdateServiceTest {
    private static final String REPO = UpdateService.defaultPrefix("owner/Studio_Tool");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void comparesVersionsNumerically() {
        assertTrue(UpdateService.isNewer("2.1.10", "2.1.9"));
        assertTrue(UpdateService.isNewer("v2.2", "2.1.4"));
        assertTrue(UpdateService.isNewer("2.1.4", "dev"));
        assertFalse(UpdateService.isNewer("2.1.4", "2.1.4"));
        assertFalse(UpdateService.isNewer("2.1.3", "2.1.4"));
        assertFalse(UpdateService.isNewer("2.1.4", "2.1.4.0"));
    }

    @Test
    void picksSetupAssetWithDigest() throws Exception {
        var rel = json.readTree("""
                {"tag_name":"v2.1.5","body":"Sửa lỗi","published_at":"2026-12-11T02:00:00Z","html_url":"https://github.com/owner/Studio_Tool/releases/tag/v2.1.5",
                 "assets":[
                  {"name":"StudioTool-2.1.5-win64.zip","browser_download_url":"https://github.com/owner/Studio_Tool/releases/download/v2.1.5/StudioTool-2.1.5-win64.zip","size":5},
                  {"name":"StudioTool-Setup-2.1.5.exe","browser_download_url":"https://github.com/owner/Studio_Tool/releases/download/v2.1.5/StudioTool-Setup-2.1.5.exe","size":123,"digest":"sha256:ABCDEF"}]}
                """);
        var r = UpdateService.parseRelease(rel, REPO);
        assertEquals("2.1.5", r.version());
        assertEquals(123, r.size());
        assertEquals("abcdef", r.sha256());
        assertEquals("Sửa lỗi", r.notes());
    }

    @Test
    void ignoresForeignUrlsDraftsAndMissingSetup() throws Exception {
        assertNull(UpdateService.parseRelease(json.readTree("""
                {"tag_name":"v9","assets":[{"name":"StudioTool-Setup-9.0.0.exe","browser_download_url":"https://evil.example/StudioTool-Setup-9.0.0.exe","size":1}]}
                """), REPO));
        assertNull(UpdateService.parseRelease(json.readTree("""
                {"tag_name":"v9","draft":true,"assets":[{"name":"StudioTool-Setup-9.0.0.exe","browser_download_url":"https://github.com/owner/Studio_Tool/releases/download/v9/StudioTool-Setup-9.0.0.exe","size":1}]}
                """), REPO));
        assertNull(UpdateService.parseRelease(json.readTree("{\"tag_name\":\"v9\",\"assets\":[]}"), REPO));
    }
}
