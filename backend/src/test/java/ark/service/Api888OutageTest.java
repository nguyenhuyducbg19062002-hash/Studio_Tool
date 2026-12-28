package ark.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class Api888OutageTest {
    private static final String RAW = "video_generation_failed – 生成服务暂时不稳定，请先查看任务状态，避免重复提交。";
    private final Instant t0 = Instant.parse("2026-12-28T16:20:00Z");

    @Test
    void onlyServiceTroubleCounts() {
        assertTrue(Api888Outage.unstable(RAW));
        assertFalse(Api888Outage.unstable("本次生成未完成，暂时无法确定具体原因。"));
        assertFalse(Api888Outage.unstable("content policy"));
        assertFalse(Api888Outage.unstable(null));
        assertEquals("video_generation_failed – dịch vụ tạo video của 888API đang trục trặc", ClipRunnerApi888.api888Vietnamese(RAW));
    }

    @Test
    void clipsInSameBreakCountOnceThenWaitsGrowThenPause() {
        Api888Outage o = new Api888Outage();
        Instant first = o.failed(1L, "m", t0).until();
        assertEquals(t0.plus(Duration.ofMinutes(2)), first);
        assertEquals(first, o.failed(1L, "m", t0.plusSeconds(30)).until());
        Instant now = first.plusSeconds(40);
        for (int r = 2; r <= Api888Outage.WAITS.length; r++) {
            Api888Outage.Decision d = o.failed(1L, "m", now);
            assertEquals(r, d.round());
            assertEquals(now.plus(Api888Outage.WAITS[r - 1]), d.until());
            now = d.until().plusSeconds(40);
        }
        assertNull(o.failed(1L, "m", now).until());
        assertEquals(1, o.failed(1L, "m", now.plusSeconds(60)).round());
    }

    @Test
    void successOtherModelOrLongQuietStartsOver() {
        Api888Outage o = new Api888Outage();
        o.failed(1L, "m", t0);
        assertEquals(2, o.failed(1L, "m", t0.plusSeconds(150)).round());
        assertEquals(1, o.failed(1L, "khac", t0.plusSeconds(150)).round());
        o.succeeded(1L, "m", 5L);
        assertEquals(1, o.failed(1L, "m", t0.plusSeconds(160)).round());
        assertEquals(1, o.failed(1L, "m", t0.plus(Duration.ofHours(3))).round());
    }

    @Test
    void oneClipCannotBeResentForever() {
        Api888Outage o = new Api888Outage();
        for (int i = 0; i < Api888Outage.CLIP_MAX; i++) assertFalse(o.clipExhausted(7L));
        assertTrue(o.clipExhausted(7L));
    }
}
