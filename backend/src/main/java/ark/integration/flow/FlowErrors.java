package ark.integration.flow;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phân loại lỗi Google Flow và giải thích bằng tiếng Việt (theo flowError.js + contentErrors.js + accountPool.js của Vidora).
 * Muốn thêm mã lỗi / đổi lời giải thích thì sửa ở đây.
 */
public final class FlowErrors {
    private FlowErrors() {}

    public enum Kind {
        /** Cookie hết hạn / chưa đăng nhập (401). */
        AUTHENTICATION,
        /** Google từ chối truy cập (403). */
        FORBIDDEN,
        /** Hết lượt tạo trong ngày. */
        DAILY_QUOTA,
        /** Hết credit / khoá credit. */
        CREDIT,
        /** Google bận / chặn tạm do gửi dồn dập / từ chối RPC tạm thời – thử lại sau. */
        BUSY,
        /** Captcha rỗng / hết hạn. */
        CAPTCHA,
        /** Mạng / máy chủ Google lỗi 5xx. */
        NETWORK,
        /** Nội dung prompt / ảnh bị chặn. */
        CONTENT,
        /** Ảnh đầu vào bị chặn (sở hữu trí tuệ). */
        INPUT_IMAGE,
        OTHER
    }

    /** Lỗi của tài khoản (không phải prompt): đổi tài khoản khác. */
    public static boolean isAccount(Kind k) {
        return k == Kind.AUTHENTICATION || k == Kind.FORBIDDEN || k == Kind.DAILY_QUOTA || k == Kind.CREDIT;
    }

    public static Kind kind(String code, int httpStatus, String message) {
        String t = ((code == null ? "" : code) + " " + (message == null ? "" : message)).toUpperCase(Locale.ROOT);
        if (t.contains("PUBLIC_ERROR_IP_INPUT_IMAGE")) return Kind.INPUT_IMAGE;
        if (t.contains("DAILY_QUOTA_REACHED") || t.contains("USER_QUOTA_REACHED") || t.contains("QUOTA_EXCEEDED")) return Kind.DAILY_QUOTA;
        if (Pattern.compile("PUBLIC_ERROR_[A-Z_]*(CREDIT|INSUFFICIENT|BALANCE)").matcher(t).find() || t.contains("CREDIT_LOCKED")) return Kind.CREDIT;
        if (Pattern.compile("UNUSUAL_ACTIVITY|RESOURCE_EXHAUSTED|PROJECT_LIMIT|FLOW_BUSY|THROTTLED|TOO_MANY_REQUESTS|FLOW_RPC_E_").matcher(t).find()) {
            return Kind.BUSY;
        }
        if (Pattern.compile("PUBLIC_ERROR_(UNSAFE_GENERATION|PROMINENT_PEOPLE)").matcher(t).find()) return Kind.CONTENT;
        if (httpStatus == 401 || "401".equals(code) || t.contains("UNAUTHORIZED")) return Kind.AUTHENTICATION;
        if (httpStatus == 403) return Kind.FORBIDDEN;
        if (t.contains("CAPTCHA")) return Kind.CAPTCHA;
        if (httpStatus == 429) return Kind.BUSY;
        if (httpStatus >= 500 || t.contains("NETWORK")) return Kind.NETWORK;
        return Kind.OTHER;
    }

    /** Lời giải thích một mã PUBLIC_ERROR_ Google trả về. */
    public record Explanation(String title, String hint) {}

    private static final Map<String, Explanation> PUBLIC_CODES = Map.of(
            "PUBLIC_ERROR_UNSAFE_GENERATION", new Explanation("Google chặn nội dung theo chính sách an toàn",
                    "Sửa prompt của cảnh: bỏ hoặc thay tên người thật / nghệ sĩ / thương hiệu, mô tả bạo lực, nội dung nhạy cảm; nếu dùng ảnh tham chiếu thì kiểm tra cả ảnh."),
            "PUBLIC_ERROR_IP_INPUT_IMAGE", new Explanation("Google từ chối ảnh đầu vào (sở hữu trí tuệ)",
                    "Đổi ảnh tham chiếu của cảnh này (ảnh giống nhân vật / logo / tác phẩm có bản quyền hoặc người nổi tiếng). Prompt có thể giữ nguyên."),
            "PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED", new Explanation("Google chặn vì khuôn mặt giống người nổi tiếng",
                    "Thường do ảnh tham chiếu nhân vật trông giống người nổi tiếng có thật. Tạo lại ảnh nhân vật với nét mặt đời thường, riêng biệt hơn rồi chạy lại; nếu không phải ảnh thì xem prompt có tên người thật không."),
            "PUBLIC_ERROR_UNUSUAL_ACTIVITY", new Explanation("Google tạm chặn do gửi quá dồn dập",
                    "Không cần sửa prompt. Chờ 1–2 phút rồi thử lại, hoặc giảm số luồng."),
            "PUBLIC_ERROR_USER_QUOTA_REACHED", new Explanation("Tài khoản Google đã hết hạn mức tạo (quota)",
                    "Không cần sửa prompt. Dùng tài khoản khác, hoặc chờ Google mở lại hạn mức (thường sang ngày / chu kỳ mới)."),
            "PUBLIC_ERROR_DAILY_QUOTA_REACHED", new Explanation("Tài khoản hết lượt tạo trong ngày",
                    "Không cần sửa prompt. Tạo lại bằng tài khoản khác hoặc chờ sang ngày."));

    private static final List<String[]> REASONS = List.of(
            new String[] {"IP_PROHIBITED|COPYRIGHT|TRADEMARK", "liên quan sở hữu trí tuệ / bản quyền / thương hiệu"},
            new String[] {"CELEBRITY|PROMINENT|PUBLIC_FIGURE|FAMOUS|ARTIST", "liên quan người nổi tiếng / nghệ sĩ"},
            new String[] {"CHILD|MINOR", "liên quan trẻ em"},
            new String[] {"SEXUAL|NUDITY|EXPLICIT", "nội dung tình dục / khỏa thân"},
            new String[] {"VIOLEN|GORE|BLOOD|WEAPON", "bạo lực / máu me / vũ khí"},
            new String[] {"HATE|HARASS", "thù ghét / quấy rối"},
            new String[] {"DANGEROUS|SELF_HARM|DRUG", "hành vi nguy hiểm / tự hại / chất cấm"},
            new String[] {"PERSON|PEOPLE|FACE|REAL_PERSON", "liên quan người thật / khuôn mặt"});

    private static final Pattern PUBLIC = Pattern.compile("PUBLIC_ERROR_[A-Z_]+");
    private static final Pattern REASON = Pattern.compile("PUBLIC_ERROR_[A-Z_]+;\\s*([A-Z0-9_]+)");

    /** Mã PUBLIC_ERROR_ đầu tiên trong chuỗi, hoặc null. */
    public static String publicCode(String text) {
        if (text == null) return null;
        Matcher m = PUBLIC.matcher(text);
        return m.find() ? m.group() : null;
    }

    /** Giải thích tiếng Việt cho lỗi: tiêu đề + gợi ý sửa. */
    public static Explanation explain(FlowException e) {
        String text = e.code() + " " + e.getMessage();
        String code = publicCode(text);
        Explanation known = code == null ? null : PUBLIC_CODES.get(code);
        String reasonText = null;
        Matcher r = REASON.matcher(text);
        if (r.find()) {
            for (String[] x : REASONS) if (Pattern.compile(x[0]).matcher(r.group(1)).find()) {
                reasonText = x[1];
                break;
            }
        }
        if (known != null) {
            return new Explanation(known.title() + (reasonText != null ? " (" + reasonText + ")" : ""), known.hint());
        }
        return switch (e.kind()) {
            case AUTHENTICATION -> new Explanation("Cookie hết hạn / đăng nhập lỗi", "Đăng nhập lại hoặc dán cookie mới cho tài khoản ở trang Veo.");
            case FORBIDDEN -> new Explanation("Google từ chối truy cập (403)", "Lỗi của tài khoản, không phải prompt. Kiểm tra tài khoản / proxy.");
            case DAILY_QUOTA -> PUBLIC_CODES.get("PUBLIC_ERROR_DAILY_QUOTA_REACHED");
            case CREDIT -> new Explanation("Hết credit", "Nạp thêm credit hoặc dùng tài khoản khác.");
            case BUSY -> new Explanation("Google Flow đang bận / tạm từ chối", "Không cần sửa prompt – app tự thử lại sau.");
            case CAPTCHA -> new Explanation("Không lấy được captcha", "App tự lấy captcha mới; lỗi lặp lại thì mở lại Chrome captcha.");
            case NETWORK -> new Explanation("Lỗi mạng / máy chủ Google", "App tự thử lại sau.");
            default -> new Explanation(code != null ? "Google báo " + code : "Google Flow báo lỗi", "");
        };
    }
}
