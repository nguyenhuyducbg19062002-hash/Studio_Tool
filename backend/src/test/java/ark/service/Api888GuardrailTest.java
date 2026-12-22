package ark.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ark.integration.api888.Api888Exception;

/** GPT Image chặn nhầm prompt (22/12/2026, LOC-LINDEN-LIVING-ROOM.space): tự thử lại, không báo lỗi ngay. */
class Api888GuardrailTest {
    @Test
    void openAiGuardrailIsRetryable() {
        assertTrue(ScriptImageRunner.guardrail(new Api888Exception(400, "upstream_error", "upstream_error – {\"error\":{\"message\":\"We’re so sorry, "
                + "but the prompt may violate our guardrails around harassment, discrimination, bullying, or similar prohibited content.\"}}", null)));
        assertTrue(ScriptImageRunner.guardrail(new Api888Exception(400, null, "Your request was rejected as a result of our safety system.", null)));
        assertFalse(ScriptImageRunner.guardrail(new Api888Exception(400, null, "invalid size", null)));
        assertFalse(ScriptImageRunner.guardrail(new Api888Exception(500, null, "guardrail service down", null)));
    }
}
