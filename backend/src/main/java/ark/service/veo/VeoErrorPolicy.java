package ark.service.veo;

import ark.integration.veo.VeoException;

/**
 * Quyết định làm gì khi Veo lỗi. Không đụng DB – ScriptRunner thực hiện quyết định.
 * <ul>
 * <li>Lỗi tạm thời (Flow bận, engine mất job / mất kết nối): thử lại Veo tới "Số lần thử", hết lượt thì chuyển Seedance;</li>
 * <li>Lỗi tài khoản (đăng nhập, hết credit / quota, hết tài khoản, engine không bật được): chuyển Seedance, không thì tạm dừng dự án;</li>
 * <li>Lỗi nội dung / tham số / clip không hợp với Veo: chuyển Seedance, không thì clip lỗi.</li>
 * </ul>
 * Muốn đổi luật chuyển Veo → Seedance thì sửa ở đây.
 */
public final class VeoErrorPolicy {
    private VeoErrorPolicy() {}

    public enum Action {
        /** Thử lại Veo (tính một lần thử, gửi job mới). */
        RETRY,
        /** Chuyển clip sang Seedance. */
        FALLBACK,
        /** Đưa clip về hàng đợi và tạm dừng dự án (cần sửa tài khoản). */
        PAUSE,
        /** Clip lỗi. */
        FAIL
    }

    /** Quyết định + lời giải thích tiếng Việt hiện trên giao diện. */
    public record Decision(Action action, String message) {}

    /**
     * @param attempt    số lần thử sau lần này (attempt hiện tại + 1)
     * @param maxAttempts "Số lần thử" của dự án
     * @param fallback   dự án bật "Veo lỗi thì chuyển sang Seedance"
     */
    public static Decision decide(Exception e, int attempt, int maxAttempts, boolean fallback) {
        if (e instanceof VeoGaveUp g) {
            String msg = g.getMessage();
            if (fallback) return new Decision(Action.FALLBACK, msg);
            return new Decision(g.account() ? Action.PAUSE : Action.FAIL, msg);
        }
        VeoException ve = (VeoException) e;
        String msg = label(ve);
        if (isTransient(ve)) {
            if (attempt < maxAttempts || !fallback) return new Decision(Action.RETRY, msg);
            return new Decision(Action.FALLBACK, "hết " + maxAttempts + " lần thử Veo – " + msg);
        }
        if (fallback) return new Decision(Action.FALLBACK, msg);
        return new Decision(ve.account() ? Action.PAUSE : Action.FAIL, msg);
    }

    /** Lỗi tạm thời: engine báo thử lại được, engine mất job (404) hoặc lỗi máy chủ. Lỗi tài khoản không tính. */
    static boolean isTransient(VeoException ve) {
        return !ve.account() && (ve.retryable() || ve.status() == 404 || ve.status() >= 500);
    }

    /** "Veo [MÃ LỖI]: lời giải thích". */
    public static String label(VeoException ve) {
        return "Veo" + (ve.code().isEmpty() ? "" : " [" + ve.code() + "]") + ": " + ve.getMessage();
    }
}
