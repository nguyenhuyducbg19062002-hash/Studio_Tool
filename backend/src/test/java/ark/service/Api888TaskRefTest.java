package ark.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** taskId clip 888API ghi kèm tài khoản đã gửi; clip bản cũ (không có tài khoản) vẫn đọc được. */
class Api888TaskRefTest {
    @Test
    void storesAndReadsAccount() {
        String t = ClipRunnerApi888.api888TaskRef("3", "task_ab:c");
        assertEquals("888:a3:task_ab:c", t);
        assertArrayEquals(new String[] {"3", "task_ab:c"}, ClipRunnerApi888.parseApi888TaskRef(t));
        assertArrayEquals(new String[] {null, "task_old"}, ClipRunnerApi888.parseApi888TaskRef("888:task_old"));
    }
}
