package ark.integration;

import java.util.Map;

import ark.integration.byteplus.Json;

/** Trả lời 2xx, không có mã việc / ảnh, nhưng nói rõ lý do từ chối: chưa nhận, gửi lại y nguyên cũng vậy. */
public final class SubmitRefused extends java.io.IOException implements ProviderError {
    private SubmitRefused(String who, String why) {
        super(who + " từ chối: " + why);
    }

    /** Trả lời có nêu lỗi thì ném ra; không nêu gì thì thôi (chưa chắc). */
    public static void check(String who, Map<String, Object> answer) throws SubmitRefused {
        Object first = Json.list(answer, "data").isEmpty() ? null : Json.list(answer, "data").get(0);
        for (Object at : new Object[] {answer, first}) {
            Object error = at instanceof Map<?, ?> m ? m.get("error") : null;
            String why = error instanceof Map ? Json.str(error, "message") : error instanceof String s ? s : null;
            if (why != null && !why.isBlank()) throw new SubmitRefused(who, why);
        }
    }

    @Override
    public boolean refused() {
        return true;
    }
}
