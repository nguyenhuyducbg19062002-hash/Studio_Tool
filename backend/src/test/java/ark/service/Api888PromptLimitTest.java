package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ark.integration.flow.FlowErrors;

class Api888PromptLimitTest {
    @Test
    void readsLimitFromServerError() {
        assertEquals(5000, ClipRunnerApi888.promptLimit("generation_failed – POST /: Your prompt cannot exceed 5000 characters."));
        assertNull(ClipRunnerApi888.promptLimit("generation_failed – content policy"));
        assertNull(ClipRunnerApi888.promptLimit(null));
    }

    @Test
    void compactKeepsWordsDropsExtraSpace() {
        assertEquals("a b\nc\n\nd", ClipRunnerApi888.compactPrompt("  a   b \r\n c\n\n\n\n d  "));
    }

    @Test
    void friendlyMessage() {
        String msg = ClipRunnerApi888.promptTooLong(6200, 5000, "seedance2.0-fast-720p");
        assertTrue(FlowErrors.friendly(msg).title().contains("Prompt dài"));
        assertTrue(FlowErrors.friendly("Hết 3 lần thử: 888API báo lỗi: generation_failed – POST /: Your prompt cannot exceed 5000 characters.")
                .title().contains("Prompt dài"));
        assertEquals(5000, Api888Service.model("seedance2.0-fast-720p").promptMax());
        assertTrue(FlowErrors.friendly("888API: model_retired – 该模型已下架，请改用其他模型").title().contains("ngừng model"));
    }
}
