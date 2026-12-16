package ark.integration.flow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Đọc phản hồi batchexecute + phân loại lỗi giống Vidora (flowRpcResponse.js, executeFlowRpc, flowError.js). */
class FlowClientTest {
    static String frame(String line) {
        return ")]}'\n\n" + line.length() + "\n" + line + "\n25\n[[\"e\",4,null,null,180]]\n";
    }

    @Test
    void readsWrbFrPayload() {
        Object r = FlowClient.readResponse("nzlxg", 200, frame("[[\"wrb.fr\",\"nzlxg\",\"[1250,null,3]\",null,null,null,\"generic\"],[\"di\",42]]"));
        assertEquals("[1250, null, 3]", String.valueOf(r).replace(".0", ""));
    }

    @Test
    void unauthorizedEnvelopeIsExpired() {
        FlowException e = assertThrows(FlowException.class,
                () -> FlowClient.readResponse("nzlxg", 200, ")]}'\n\n40\n[[\"er\",null,null,null,null,401,null,null,null,3]]\n"));
        assertTrue(e.expired());
        assertEquals(FlowErrors.Kind.AUTHENTICATION, e.kind());
    }

    @Test
    void publicErrorCodeWithReason() {
        String text = frame("[[\"wrb.fr\",\"fZytfe\",null,null,null,[3,null,[[\"type.googleapis.com/x\",[\"PUBLIC_ERROR_UNSAFE_GENERATION; CELEBRITY_FILTER\"]]]],\"generic\"]]");
        FlowException e = assertThrows(FlowException.class, () -> FlowClient.readResponse("fZytfe", 200, text));
        assertEquals("PUBLIC_ERROR_UNSAFE_GENERATION", e.code());
        assertEquals(FlowErrors.Kind.CONTENT, e.kind());
        FlowErrors.Explanation x = FlowErrors.explain(e);
        assertTrue(x.title().startsWith("Google chặn nội dung"), x.title());
        assertTrue(x.title().contains("người nổi tiếng"), x.title());
    }

    @Test
    void envelopeErrorIsBusyAndRetryable() {
        FlowException e = assertThrows(FlowException.class,
                () -> FlowClient.readResponse("fZytfe", 200, ")]}'\n\n25\n[[\"e\",4,null,null,180]]\n"));
        assertEquals("FLOW_RPC_E_4", e.code());
        assertTrue(e.retryable());
    }

    @Test
    void errorKinds() {
        assertEquals(FlowErrors.Kind.DAILY_QUOTA, new FlowException("PUBLIC_ERROR_DAILY_QUOTA_REACHED", 200, "x").kind());
        assertEquals(FlowErrors.Kind.CREDIT, new FlowException("PUBLIC_ERROR_INSUFFICIENT_CREDITS", 200, "x").kind());
        assertEquals(FlowErrors.Kind.DAILY_QUOTA, new FlowException("PUBLIC_ERROR_USER_QUOTA_REACHED", 200, "x").kind());
        assertTrue(FlowErrors.isAccount(FlowErrors.Kind.DAILY_QUOTA));
        assertEquals(FlowErrors.Kind.BUSY, new FlowException("PUBLIC_ERROR_UNUSUAL_ACTIVITY", 200, "x").kind());
        assertEquals(FlowErrors.Kind.INPUT_IMAGE, new FlowException("PUBLIC_ERROR_IP_INPUT_IMAGE", 200, "x").kind());
        assertEquals(FlowErrors.Kind.FORBIDDEN, new FlowException("HTTP_403", 403, "x").kind());
        assertEquals(FlowErrors.Kind.NETWORK, new FlowException("HTTP_502", 502, "x").kind());
        assertTrue(FlowErrors.isAccount(FlowErrors.Kind.CREDIT));
        // UNUSUAL_ACTIVITY lặp lại → lỗi tài khoản (loại tạm), lời giải thích không phải "gửi dồn dập"
        FlowException suspected = new FlowException(FlowErrors.SUSPECTED_CODE, 0, "Google báo UNUSUAL_ACTIVITY 3 đợt liền");
        assertEquals(FlowErrors.Kind.SUSPECTED, suspected.kind());
        assertTrue(FlowErrors.isAccount(suspected.kind()));
        assertTrue(FlowErrors.explain(suspected).title().contains("nghi ngờ"));
    }

    @Test
    void mergesSetCookie() {
        assertEquals("SID=1; HSID=new; NID=3",
                FlowClient.mergeCookies("SID=1; HSID=2", List.of("HSID=new; Path=/; Secure", "NID=3; HttpOnly", "BAD")));
    }
}
