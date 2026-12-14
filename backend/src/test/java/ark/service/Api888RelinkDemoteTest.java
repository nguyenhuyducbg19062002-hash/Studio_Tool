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
        List<String> ring = Api888Service.rotate(List.of("Litterbox", "pomf2.lain.la", "uguu.se"), 3);
        assertEquals(List.of("Litterbox", "pomf2.lain.la", "uguu.se"), ring);
        assertEquals(List.of("pomf2.lain.la", "uguu.se", "Litterbox"),
                Api888Service.demote(ring, Function.identity(), List.of("Litterbox")));
    }

    @Test
    void litterboxDownAndBadHostBothDemoted() {
        List<String> order = List.of("Litterbox", "pomf2.lain.la", "uguu.se");
        assertEquals(List.of("uguu.se", "Litterbox", "pomf2.lain.la"),
                Api888Service.demote(order, Function.identity(), List.of("Litterbox", "pomf2.lain.la")));
        assertEquals(order, Api888Service.demote(order, Function.identity(), List.of()));
    }

    @Test
    void hostOfLink() {
        assertEquals("Litterbox", Api888Service.hostOf("https://litter.catbox.moe/abc.png"));
        assertEquals("pomf2.lain.la", Api888Service.hostOf("https://pomf2.lain.la/f/x.png"));
        assertEquals("uguu.se", Api888Service.hostOf("https://d.uguu.se/x.png"));
        assertEquals("TOS", Api888Service.hostOf("https://ark-bucket.tos-ap-southeast-1.bytepluses.com/x.png?X-Tos-Signature=1"));
    }
}
