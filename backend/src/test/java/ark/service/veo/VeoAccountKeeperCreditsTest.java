package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import ark.integration.flow.FlowErrors;

/** Tài khoản bị loại vì hết credit / quota chỉ được dùng lại khi credit tăng (16/12/2026: 2 credit, video cần 5 → lặp lỗi mỗi phút). */
class VeoAccountKeeperCreditsTest {
    private final VeoAccountKeeper keeper = new VeoAccountKeeper(null, null, null, null, null, null, null, null, null);

    private static VeoAccountPool.Bench bench(FlowErrors.Kind kind) {
        return new VeoAccountPool.Bench(Instant.now().plusSeconds(1800), "x", kind);
    }

    @Test
    void lowCreditsDoNotUnbenchUntilTheyGoUp() {
        VeoAccountPool.Bench b = bench(FlowErrors.Kind.DAILY_QUOTA);
        assertFalse(keeper.creditsBack(b, 2, 2), "vẫn 2 credit → chờ");
        assertFalse(keeper.creditsBack(b, 2, 2), "kiểm tra lần sau vẫn 2 → chờ");
        assertTrue(keeper.creditsBack(b, 2, 1000), "nạp thêm / Google đặt lại → dùng tiếp");

        VeoAccountPool.Bench c = bench(FlowErrors.Kind.CREDIT);
        assertFalse(keeper.creditsBack(c, 0, 0));
        assertTrue(keeper.creditsBack(c, 0, 5));
    }

    @Test
    void otherReasonsKeepOldRule() {
        assertTrue(keeper.creditsBack(bench(FlowErrors.Kind.AUTHENTICATION), 2, 2), "đăng nhập lại xong, còn credit → dùng tiếp");
        assertFalse(keeper.creditsBack(bench(FlowErrors.Kind.FORBIDDEN), 2, 0));
        assertTrue(keeper.creditsBack(bench(FlowErrors.Kind.CREDIT), null, null), "không đọc được credit → như cũ");
    }
}
