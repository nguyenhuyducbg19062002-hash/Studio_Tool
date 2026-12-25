package ark.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 888API không đọc được link ảnh → lần đổi link sau dùng chỗ để ảnh khác (10/12/2026, IDEA 40: 7/10 clip lỗi, 3 lần đều Litterbox). */
class Api888RelinkRotationTest {

    @Test
    void eachRelinkStartsAtNextHost() {
        List<String> ring = List.of("Litterbox", "lain.la", "uguu.se", "TOS");
        assertEquals(List.of("lain.la", "uguu.se", "TOS", "Litterbox"), Api888ImageHosts.rotate(ring, 1));
        assertEquals(List.of("uguu.se", "TOS", "Litterbox", "lain.la"), Api888ImageHosts.rotate(ring, 2));
        assertEquals(List.of("TOS", "Litterbox", "lain.la", "uguu.se"), Api888ImageHosts.rotate(ring, 3));
        assertEquals(ring, Api888ImageHosts.rotate(ring, 4));
    }

    @Test
    void relinksCoverEveryHost() {
        // lần đầu Litterbox + 3 lần đổi link = đủ 4 chỗ (khi có AK/SK cho TOS)
        assertEquals(3, ScriptRunner.API888_REF_RELINKS);
    }
}
