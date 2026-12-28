package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.ConnectException;
import org.junit.jupiter.api.Test;

/** Chỗ để ảnh tạm cho 888API: đọc link trả về, thứ tự dự phòng, câu báo lỗi mạng. */
class Api888ImageHostsTest {

    @Test
    void readsDirectLinkOfEachHost() {
        assertEquals("https://d.tmpfile.link/public/a/x.png", Api888ImageHosts.jsonLink(
                "{\"fileName\":\"x.png\",\"downloadLink\":\"https://d.tmpfile.link/public/a/x.png\",\"downloadLinkEncoded\":\"https://khac\"}", "downloadLink"));
        assertEquals("https://pomf2.lain.la/f/a.png",
                Api888ImageHosts.jsonLink("{\"files\":[{\"url\": \"https:\\/\\/pomf2.lain.la\\/f\\/a.png\"}]}", "url"));
        assertNull(Api888ImageHosts.jsonLink("<html>403</html>", "url"));
    }

    @Test
    void uploadDeclaresImageType() {
        assertEquals("image/png", Api888Service.Multipart.contentType("A.PNG"));
        assertEquals("image/jpeg", Api888Service.Multipart.contentType("a.jpeg"));
        assertEquals("application/octet-stream", Api888Service.Multipart.contentType("a.bin"));
    }

    @Test
    void tmpfileIsFirstFallback() {
        assertEquals("tmpfile.link", Api888Service.FALLBACKS.get(0).name());
    }

    @Test
    void networkErrorWithoutMessageIsNotNull() {
        assertEquals("không kết nối được (ConnectException)", Api888ImageHosts.reason(new ConnectException()));
    }
}
