package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ark.entity.ScriptClip;

/** Tên file video = số thứ tự prompt + mã (23/12/2026); quét thư mục nhận cả tên mới lẫn tên cũ. */
class VideoNameTest {
    private static ScriptClip clip(int seq, String code) {
        ScriptClip c = new ScriptClip();
        c.setSeq(seq);
        c.setCode(code);
        return c;
    }

    @Test
    void nameStartsWithPromptOrder() {
        assertEquals("012_EP03-S1-A", ProjectFolderService.videoBaseName(clip(12, "EP03-S1-A")));
        assertEquals("1234_EP99-S9-Z", ProjectFolderService.videoBaseName(clip(1234, "EP99-S9-Z")));
        assertEquals("007", ProjectFolderService.videoBaseName(clip(3, "007")), "mã đã là số thì giữ nguyên");
    }

    @Test
    void scanMatchesNewAndOldNames() {
        assertTrue(ProjectFolderService.videoOfClip("012_EP03-S1-A.mp4", "EP03-S1-A"));
        assertTrue(ProjectFolderService.videoOfClip("012_EP03-S1-A_v2.mp4", "EP03-S1-A"));
        assertTrue(ProjectFolderService.videoOfClip("EP03-S1-A.mp4", "EP03-S1-A"), "tên cũ vẫn nhận");
        assertFalse(ProjectFolderService.videoOfClip("012_EP03-S1-AB.mp4", "EP03-S1-A"));
        assertFalse(ProjectFolderService.videoOfClip("012_EP03-S1-B.mp4", "EP03-S1-A"));
    }
}
