package ark.integration.flow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lỗi kỹ thuật (kể cả lỗi đã lưu từ trước) phải thành lời dễ hiểu cho người dùng. */
class FlowErrorsFriendlyTest {
    @Test
    void contentCodesBecomePlainVietnamese() {
        var audio = FlowErrors.friendly("Veo [PUBLIC_ERROR_AUDIO_FILTERED]: Google báo PUBLIC_ERROR_AUDIO_FILTERED (Google Flow báo lỗi…)");
        assertEquals("Google chặn phần âm thanh / lời thoại của video", audio.title());
        assertTrue(audio.hint().contains("Sửa câu thoại"));
        assertEquals("PUBLIC_ERROR_AUDIO_FILTERED", audio.code());

        var minor = FlowErrors.friendly("Veo [PUBLIC_ERROR_MINOR]: Google báo PUBLIC_ERROR_MINOR (Google Flow báo lỗi)");
        assertTrue(minor.title().contains("trẻ em"), minor.title());
        assertTrue(minor.hint().contains("người lớn"));

        var unknown = FlowErrors.friendly("Veo [PUBLIC_ERROR_SOMETHING_NEW]: …");
        assertEquals("Google từ chối tạo (mã SOMETHING_NEW)", unknown.title());
        assertTrue(unknown.hint().contains("Tạo lại"));
    }

    @Test
    void appCodesExplainWhatToDo() {
        var noId = FlowErrors.friendly("Veo [NO_VIDEO_ID]: Google Flow báo lỗi (Không lấy được Video ID từ Google Flow: [...])");
        assertEquals("Google Flow không nhận lệnh tạo video", noId.title());
        assertTrue(noId.hint().contains("credit"));
        var quota = FlowErrors.friendly("Veo [PUBLIC_ERROR_USER_QUOTA_REACHED]: …");
        assertTrue(quota.title().contains("hết credit"), quota.title());
        assertNull(FlowErrors.friendly("Seedance: lỗi gì đó khác"));
    }

    @Test
    void contentErrorsAreNotRetriedAsBusy() {
        assertEquals(FlowErrors.Kind.CONTENT, FlowErrors.kind("PUBLIC_ERROR_AUDIO_FILTERED", 400, ""));
        assertEquals(FlowErrors.Kind.CONTENT, FlowErrors.kind("PUBLIC_ERROR_MINOR", 400, ""));
    }
}
