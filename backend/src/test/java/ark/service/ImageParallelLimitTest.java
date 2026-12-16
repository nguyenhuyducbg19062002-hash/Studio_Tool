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
        assertEquals(30, ScriptImageRunner.imageLimit(project(100), 0, null, 1, 30), "1 tài khoản: tối đa 30 ảnh");
        assertEquals(8, ScriptImageRunner.imageLimit(project(20), 0, null, 2, 4), "2 tài khoản × 4 ảnh");
        assertEquals(50, ScriptImageRunner.imageLimit(project(100), 0, null, 3, 30), "nhiều tài khoản: cả app tối đa 50");
        assertEquals(3, ScriptImageRunner.imageLimit(project(3), 0, null, 2, 30), "Chạy song song nhỏ hơn thì giữ");
        assertEquals(20, ScriptImageRunner.imageLimit(project(20), 0, null, 0, 30), "không phải Flow (Seedream): không giới hạn theo tài khoản");
    }

    @Test
    void throttledThenRampsUp() {
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 3, 2, 0, 30), "đang bị chặn: 2 ảnh");
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 0, 2, 0, 30), "vừa hết chặn: bắt đầu lại từ 2");
        assertEquals(5, ScriptImageRunner.imageLimit(project(20), 0, 5, 0, 30), "mỗi ảnh tạo được +1");
        assertEquals(4, ScriptImageRunner.imageLimit(project(20), 0, 9, 1, 4), "không vượt trần theo tài khoản");
    }
}
