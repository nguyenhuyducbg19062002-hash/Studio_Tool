package ark.service;

import ark.entity.ScriptProject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Số ảnh tham chiếu gửi cùng lúc (10/12/2026, IDEA 40: Chạy song song 20 trên 1 tài khoản Google → Flow báo UNUSUAL_ACTIVITY,
 * dự án nghỉ 5 phút, 1 ảnh tạo được là nhảy lại 20 ảnh → bị chặn tiếp).
 */
class ImageParallelLimitTest {

    private static ScriptProject project(int maxParallel) {
        ScriptProject p = new ScriptProject();
        p.setMaxParallel(maxParallel);
        return p;
    }

    @Test
    void flowCapsPerGoogleAccount() {
        assertEquals(4, ScriptImageRunner.imageLimit(project(20), 0, null, 1), "1 tài khoản: tối đa 4 ảnh");
        assertEquals(8, ScriptImageRunner.imageLimit(project(20), 0, null, 2), "2 tài khoản: tối đa 8 ảnh");
        assertEquals(3, ScriptImageRunner.imageLimit(project(3), 0, null, 2), "Chạy song song nhỏ hơn thì giữ");
        assertEquals(20, ScriptImageRunner.imageLimit(project(20), 0, null, 0), "không phải Flow (Seedream): không giới hạn theo tài khoản");
    }

    @Test
    void throttledThenRampsUp() {
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 3, 2, 0), "đang bị chặn: 2 ảnh");
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 0, 2, 0), "vừa hết chặn: bắt đầu lại từ 2");
        assertEquals(5, ScriptImageRunner.imageLimit(project(20), 0, 5, 0), "mỗi ảnh tạo được +1");
        assertEquals(4, ScriptImageRunner.imageLimit(project(20), 0, 9, 1), "không vượt trần theo tài khoản");
    }
}
