package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

/** Đổi link ảnh 888API: chỗ vừa hỏng / Litterbox đang sập xếp cuối, không thử lại đầu tiên. */
class Api888RelinkDemoteTest {

    @Test
    void badHostGoesLast() {
        // không có TOS: lần đổi link thứ 3 vòng về Litterbox; Litterbox đang sập → xuống cuối
        List<String> ring = Api888ImageHosts.rotate(List.of("Litterbox", "pomf2.lain.la", "uguu.se"), 3);
        assertEquals(List.of("Litterbox", "pomf2.lain.la", "uguu.se"), ring);
        assertEquals(List.of("pomf2.lain.la", "uguu.se", "Litterbox"),
                Api888ImageHosts.demote(ring, Function.identity(), List.of("Litterbox")));
    }

    @Test
    void litterboxDownAndBadHostBothDemoted() {
        List<String> order = List.of("Litterbox", "pomf2.lain.la", "uguu.se");
        assertEquals(List.of("uguu.se", "Litterbox", "pomf2.lain.la"),
                Api888ImageHosts.demote(order, Function.identity(), List.of("Litterbox", "pomf2.lain.la")));
        assertEquals(order, Api888ImageHosts.demote(order, Function.identity(), List.of()));
    }
}
