package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class Api888HostTest {

    @Test
    void htmlErrorPageShowsOnlyTitle() {
        String html = "<!doctype html><html lang=\"en\"><meta charset=\"UTF-8\"><title>500 | Internal Server Error</title><body>...</body></html>";
        assertEquals("500 | Internal Server Error", Api888Service.shortBody(html));
    }

    @Test
    void htmlWithoutTitleIsDropped() {
        assertEquals("", Api888Service.shortBody("<html><body>oops</body></html>"));
    }

    @Test
    void plainTextIsKeptAndTrimmed() {
        assertEquals("No file!", Api888Service.shortBody("No file!\n"));
        assertEquals(151, Api888Service.shortBody("x".repeat(400)).length());
    }
}
