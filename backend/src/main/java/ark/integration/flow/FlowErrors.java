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
        /** Google báo UNUSUAL_ACTIVITY lặp lại dù gửi thưa: tài khoản / Chrome captcha bị nghi ngờ (FlowRpcGate.unusual). */
        SUSPECTED,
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
        return k == Kind.AUTHENTICATION || k == Kind.FORBIDDEN || k == Kind.DAILY_QUOTA || k == Kind.CREDIT || k == Kind.SUSPECTED;
    }

    /** Mã lỗi app khi tài khoản bị Google nghi ngờ (UNUSUAL_ACTIVITY lặp lại) → loại tạm tài khoản. */
    public static final String SUSPECTED_CODE = "FLOW_ACCOUNT_SUSPECTED";

    public static Kind kind(String code, int httpStatus, String message) {
        String t = ((code == null ? "" : code) + " " + (message == null ? "" : message)).toUpperCase(Locale.ROOT);
        if (t.contains("PUBLIC_ERROR_IP_INPUT_IMAGE")) return Kind.INPUT_IMAGE;
        if (t.contains("DAILY_QUOTA_REACHED") || t.contains("USER_QUOTA_REACHED") || t.contains("QUOTA_EXCEEDED")) return Kind.DAILY_QUOTA;
        if (Pattern.compile("PUBLIC_ERROR_[A-Z_]*(CREDIT|INSUFFICIENT|BALANCE)").matcher(t).find() || t.contains("CREDIT_LOCKED")) return Kind.CREDIT;
        // tài khoản không được dùng model (vd Veo 0 credit low_priority) – Google trả 16/12/2026 cho YhhmEf: lỗi tài khoản, đổi tài khoản
        if (t.contains("MODEL_ACCESS_DENIED")) return Kind.FORBIDDEN;
        if (t.contains(SUSPECTED_CODE)) return Kind.SUSPECTED; // trước BUSY: lời báo có chữ UNUSUAL_ACTIVITY
        if (Pattern.compile("UNUSUAL_ACTIVITY|RESOURCE_EXHAUSTED|PROJECT_LIMIT|FLOW_BUSY|THROTTLED|TOO_MANY_REQUESTS|FLOW_RPC_E_").matcher(t).find()) {
            return Kind.BUSY;
        }
        if (Pattern.compile("PUBLIC_ERROR_(UNSAFE_GENERATION|PROMINENT_PEOPLE|AUDIO_FILTERED|MINOR|CHILD|SAFETY|SEXUAL|VIOLEN)").matcher(t).find()) {
            return Kind.CONTENT;
        }
        if (httpStatus == 401 || "401".equals(code) || t.contains("UNAUTHORIZED")) return Kind.AUTHENTICATION;
        if (httpStatus == 403) return Kind.FORBIDDEN;
        if (t.contains("CAPTCHA")) return Kind.CAPTCHA;
        if (httpStatus == 429) return Kind.BUSY;
        if (httpStatus >= 500 || t.contains("NETWORK")) return Kind.NETWORK;
        return Kind.OTHER;
    }

    /** Lời giải thích một mã PUBLIC_ERROR_ Google trả về. */
    public record Explanation(String title, String hint) {}

    /** Lời khuyên chung cho mã PUBLIC_ERROR_ chưa có trong bảng. */
    static final String GENERIC_HINT = "Thường do bộ lọc nội dung của Google chặn prompt hoặc ảnh tham chiếu. Viết lại prompt nhẹ nhàng hơn "
            + "(bỏ tên người thật, cảnh bạo lực / nhạy cảm, câu thoại gay gắt) hoặc đổi ảnh tham chiếu, rồi bấm Tạo lại.";

    private static final Map<String, Explanation> PUBLIC_CODES = Map.ofEntries(
            Map.entry("PUBLIC_ERROR_UNSAFE_GENERATION", new Explanation("Google chặn nội dung theo chính sách an toàn",
                    "Sửa prompt của cảnh: bỏ hoặc thay tên người thật / nghệ sĩ / thương hiệu, mô tả bạo lực, nội dung nhạy cảm; nếu dùng ảnh tham chiếu thì kiểm tra cả ảnh.")),
            Map.entry("PUBLIC_ERROR_IP_INPUT_IMAGE", new Explanation("Google từ chối ảnh đầu vào (sở hữu trí tuệ)",
                    "Đổi ảnh tham chiếu của cảnh này (ảnh giống nhân vật / logo / tác phẩm có bản quyền hoặc người nổi tiếng). Prompt có thể giữ nguyên.")),
            Map.entry("PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED", new Explanation("Google chặn vì khuôn mặt giống người nổi tiếng",
                    "Thường do ảnh tham chiếu nhân vật trông giống người nổi tiếng có thật. Tạo lại ảnh nhân vật với nét mặt đời thường, riêng biệt hơn rồi chạy lại; nếu không phải ảnh thì xem prompt có tên người thật không.")),
            Map.entry("PUBLIC_ERROR_MODEL_ACCESS_DENIED", new Explanation("Tài khoản không được dùng model này",
                    "Không cần sửa prompt. Gói / tài khoản Google này không có quyền dùng model đã chọn (vd Veo 0 credit). "
                            + "Chọn model khác (vd Veo 3.1 Lite) hoặc dùng tài khoản khác.")),
            Map.entry("PUBLIC_ERROR_UNUSUAL_ACTIVITY", new Explanation("Google tạm chặn do gửi quá dồn dập",
                    "Không cần sửa prompt. Chờ 1–2 phút rồi thử lại, hoặc giảm số luồng.")),
            Map.entry("PUBLIC_ERROR_USER_QUOTA_REACHED", new Explanation("Tài khoản Google đã hết hạn mức tạo (quota)",
                    "Không cần sửa prompt. Dùng tài khoản khác, hoặc chờ Google mở lại hạn mức (thường sang ngày / chu kỳ mới).")),
            Map.entry("PUBLIC_ERROR_DAILY_QUOTA_REACHED", new Explanation("Tài khoản hết lượt tạo trong ngày",
                    "Không cần sửa prompt. Tạo lại bằng tài khoản khác hoặc chờ sang ngày.")),
            Map.entry("PUBLIC_ERROR_AUDIO_FILTERED", new Explanation("Google chặn phần âm thanh / lời thoại của video",
                    "Câu thoại hoặc âm thanh trong prompt bị bộ lọc chặn (chửi thề, lời lẽ gay gắt / nhạy cảm, tên bài hát, ca sĩ, giọng người thật). Sửa câu thoại cho nhẹ nhàng hơn hoặc bỏ phần mô tả nhạc / giọng nói, rồi bấm Tạo lại.")),
            Map.entry("PUBLIC_ERROR_MINOR", new Explanation("Google chặn vì cảnh có trẻ em / người dưới 18 tuổi",
                    "Prompt có nhân vật nhỏ tuổi (vd: \"mười bảy tuổi\", teen, cô bé, cậu bé, học sinh) hoặc ảnh tham chiếu trông như trẻ em. Sửa prompt mô tả nhân vật là người lớn (vd: \"young woman in her 20s\") hoặc đổi ảnh tham chiếu, rồi bấm Tạo lại.")));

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
            case SUSPECTED -> new Explanation(SUSPECTED_TITLE, SUSPECTED_HINT);
            case BUSY -> new Explanation("Google Flow đang bận / tạm từ chối", "Không cần sửa prompt – app tự thử lại sau.");
            case CAPTCHA -> new Explanation("Không lấy được captcha", "App tự lấy captcha mới; lỗi lặp lại thì mở lại Chrome captcha.");
            case NETWORK -> new Explanation("Lỗi mạng / máy chủ Google", "App tự thử lại sau.");
            default -> code != null ? new Explanation("Google từ chối tạo (mã " + code.replace("PUBLIC_ERROR_", "") + ")", GENERIC_HINT)
                    : new Explanation("Google Flow báo lỗi", "");
        };
    }

    /** Lời báo lỗi cho người dùng: tiêu đề ngắn + cách xử lý + mã gốc (để gửi hỗ trợ). */
    public record Friendly(String title, String hint, String code) {}

    /** Lỗi không phải nội dung (tài khoản / mạng / app): {chuỗi nhận diện, tiêu đề, cách xử lý}. Xét trước mã PUBLIC_ERROR_. */
    static final String SUSPECTED_TITLE = "Google nghi ngờ tài khoản / Chrome captcha (UNUSUAL_ACTIVITY lặp lại)";
    static final String SUSPECTED_HINT = "Không phải do prompt, cũng không hẳn do gửi nhanh: bị chặn cả khi gửi thưa. App đã loại tạm tài khoản 30 phút. "
            + "Vào trang Veo bấm Mở Chrome của tài khoản, vào flow.google.com xem có trang xác minh không, đăng nhập lại / lấy cookie mới; "
            + "khởi động lại Chrome captcha, đổi proxy nếu có; rồi bấm Dùng lại ngay.";

    private static final List<String[]> APP_CODES = List.of(
            new String[] {SUSPECTED_CODE, SUSPECTED_TITLE, SUSPECTED_HINT},
            new String[] {"USER_QUOTA_REACHED", "Tài khoản Google đã hết hạn mức tạo (hết credit)",
                    "Không cần sửa prompt. Thêm / dùng tài khoản khác hoặc chờ Google đặt lại credit (xem ngày đặt lại ở trang Veo), rồi bấm Tạo lại."},
            new String[] {"DAILY_QUOTA", "Tài khoản hết lượt tạo trong ngày", "Không cần sửa prompt. Dùng tài khoản khác hoặc chờ sang ngày rồi bấm Tạo lại."},
            new String[] {"UNUSUAL_ACTIVITY", "Google tạm chặn do gửi quá dồn dập", "Không cần sửa prompt. App tự nghỉ rồi chạy tiếp; lặp lại nhiều thì giảm số luồng."},
            new String[] {"NO_VIDEO_ID", "Google Flow không nhận lệnh tạo video",
                    "Không phải lỗi prompt. Thường do tài khoản Google hết credit / hết hạn mức, gửi quá dồn dập hoặc Google đang lỗi. "
                            + "Xem credit tài khoản ở trang Veo; còn credit thì chờ vài phút rồi bấm Tạo lại."},
            new String[] {"NO_CREDITS", "Không đọc được credit của tài khoản Google", "Bấm Kiểm tra ở trang Veo; vẫn lỗi thì đăng nhập lại tài khoản."},
            new String[] {"DOWNLOAD_FAILED", "Video đã tạo xong nhưng tải về máy bị lỗi", "Kiểm tra mạng / ổ đĩa còn trống rồi bấm Lấy tiếp: app tải đúng video đó, không tốn thêm."},
            new String[] {"CAPTCHA", "Không lấy được captcha của Google", "App tự lấy captcha mới; lỗi lặp lại thì vào trang Veo › Captcha bấm khởi động lại Chrome captcha."},
            new String[] {"JOB_MISSING", "Mất dấu video đang tạo", "Bấm Lấy tiếp. Vẫn không thấy thì xem lịch sử trên Google Flow trước khi bấm Tạo lại, vì có thể tốn thêm credit."},
            new String[] {"Cookie hết hạn", "Tài khoản Google hết phiên đăng nhập", "Vào trang Veo bấm Đăng nhập lại tài khoản (có lưu mật khẩu thì app tự lấy cookie mới)."},
            new String[] {"FLOW_RPC_E_", "Google Flow tạm từ chối yêu cầu", "Không cần sửa prompt – chờ vài phút rồi bấm Tạo lại."},
            new String[] {"Lỗi mạng", "Lỗi mạng khi gọi Google Flow", "Kiểm tra mạng / proxy rồi bấm Chạy lại clip lỗi: clip đã gửi thì app lấy tiếp, chưa gửi thì mới gửi."},
            new String[] {"model_retired", "888API đã ngừng model này",
                    "Chưa tạo video, không tốn tiền. Vào Cấu hình chạy chọn model 888API khác (danh sách đã cập nhật) rồi bấm Tạo lại."},
            new String[] {"Prompt quá dài", "Prompt dài hơn mức model cho phép",
                    "Chưa tạo video, không tốn tiền. Bấm Chi tiết rút gọn prompt clip này, hoặc đổi sang model nhận prompt dài hơn trong Cấu hình chạy, rồi bấm Tạo lại."},
            new String[] {"cannot exceed", "Prompt dài hơn mức model cho phép",
                    "Chưa tạo video, không tốn tiền. Bấm Chi tiết rút gọn prompt clip này, hoặc đổi sang model nhận prompt dài hơn trong Cấu hình chạy, rồi bấm Tạo lại."},
            // boyesir.com
            new String[] {"真实人物", "boyesir từ chối vì ảnh tham chiếu có người thật",
                    "Đổi ảnh tham chiếu không có mặt người thật, hoặc chọn model boyesir khác nhận người thật, rồi bấm Tạo lại (tiền đã được hoàn)."},
            new String[] {"boyesir HTTP 402", "Hết số dư boyesir", "Nạp thêm tiền trên boyesir.com (hoặc chọn model rẻ hơn) rồi bấm Chạy."},
            new String[] {"boyesir HTTP 401", "API key boyesir sai hoặc đã bị xoá", "Vào Cài đặt › boyesir nhập lại key (tạo ở boyesir.com/console › 令牌)."},
            new String[] {"boyesir HTTP 400", "boyesir không nhận tham số", "Thường do model không hỗ trợ thời lượng / tỉ lệ / độ phân giải đã chọn – đổi model hoặc cấu hình rồi bấm Tạo lại."},
            new String[] {"boyesir báo lỗi", "boyesir không tạo được video",
                    "Tiền đã được hoàn. Thường do prompt / ảnh bị bộ lọc từ chối hoặc model đang lỗi – sửa prompt, thử lại hoặc đổi model."});

    /** Dịch chuỗi lỗi kỹ thuật (kể cả lỗi đã lưu từ trước) thành lời dễ hiểu; null nếu không nhận ra (giao diện hiện chuỗi gốc). */
    public static Friendly friendly(String text) {
        if (text == null || text.isBlank()) return null;
        String code = publicCode(text);
        for (String[] a : APP_CODES) if (text.contains(a[0])) return new Friendly(a[1], a[2], code != null ? code : a[0]);
        if (code == null) return null;
        Explanation x = PUBLIC_CODES.get(code);
        if (x == null) x = new Explanation("Google từ chối tạo (mã " + code.replace("PUBLIC_ERROR_", "") + ")", GENERIC_HINT);
        String title = x.title();
        Matcher r = REASON.matcher(text);
        if (r.find()) {
            for (String[] y : REASONS) if (Pattern.compile(y[0]).matcher(r.group(1)).find()) {
                if (!title.contains(y[1].replace("liên quan ", ""))) title += " (" + y[1] + ")"; // tiêu đề đã nói thì thôi
                break;
            }
        }
        return new Friendly(title, x.hint(), code);
    }
}
