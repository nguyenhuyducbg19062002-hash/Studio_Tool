package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ark.integration.veo.VeoException;
import ark.service.veo.VeoErrorPolicy.Action;

/** Luật chuyển Veo → Seedance (không cần DB / engine). */
class VeoErrorPolicyTest {
    static VeoException content() {
        return new VeoException(0, "PUBLIC_ERROR_UNSAFE_GENERATION", "Prompt bị chặn", false, false);
    }

    static VeoException busy() {
        return new VeoException(0, "FLOW_BUSY", "Flow bận", true, false);
    }

    static VeoException account() {
        return new VeoException(0, "ALL_ACCOUNTS_UNAVAILABLE", "Hết tài khoản", false, true);
    }

    @Test
    void contentError() {
        assertEquals(Action.FALLBACK, VeoErrorPolicy.decide(content(), 1, 3, true).action());
        assertEquals(Action.FAIL, VeoErrorPolicy.decide(content(), 1, 3, false).action());
        assertTrue(VeoErrorPolicy.decide(content(), 1, 3, true).message().startsWith("Veo [PUBLIC_ERROR_UNSAFE_GENERATION]: "));
    }

    @Test
    void transientErrorRetriesThenFallsBack() {
        assertEquals(Action.RETRY, VeoErrorPolicy.decide(busy(), 1, 3, true).action());
        assertEquals(Action.RETRY, VeoErrorPolicy.decide(busy(), 2, 3, true).action());
        VeoErrorPolicy.Decision last = VeoErrorPolicy.decide(busy(), 3, 3, true);
        assertEquals(Action.FALLBACK, last.action());
        assertTrue(last.message().startsWith("hết 3 lần thử Veo"));
        assertEquals(Action.RETRY, VeoErrorPolicy.decide(busy(), 3, 3, false).action()); // transient_ tự báo lỗi khi hết lượt
        assertEquals(Action.RETRY, VeoErrorPolicy.decide(new VeoException(404, "JOB_MISSING", "mất job", true, false), 1, 3, true).action());
    }

    @Test
    void accountError() {
        assertEquals(Action.FALLBACK, VeoErrorPolicy.decide(account(), 1, 3, true).action());
        assertEquals(Action.PAUSE, VeoErrorPolicy.decide(account(), 1, 3, false).action());
        assertEquals(Action.PAUSE, VeoErrorPolicy.decide(new VeoGaveUp("Engine Veo không chạy", true, null), 1, 3, false).action());
        assertEquals(Action.FAIL, VeoErrorPolicy.decide(new VeoGaveUp("quá 3 ảnh", false, null), 1, 3, false).action());
        assertEquals(Action.FALLBACK, VeoErrorPolicy.decide(new VeoGaveUp("quá 3 ảnh", false, null), 1, 3, true).action());
    }

    @Test
    void promptBuilderRules() {
        assertEquals("9:16", VeoPromptBuilder.aspectRatio("3:4"));
        assertEquals("16:9", VeoPromptBuilder.aspectRatio("1:1"));
    }
}
