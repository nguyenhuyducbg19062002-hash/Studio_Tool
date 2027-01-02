package ark.exception;

import java.util.regex.Pattern;

/** Đổi câu lỗi kỹ thuật thành lời cho người dùng: chuyện gì, đã gửi / mất tiền chưa, làm gì tiếp. Chi tiết gốc nằm trong log. */
public final class PlainError {
    /** Việc đã tới nhà cung cấp chưa. */
    public enum Sent { NO, MAYBE, YES }

    public record Text(String title, String hint) {
        public String line() {
            return title + ". " + hint;
        }
    }

    private static final Pattern HTTP = Pattern.compile("(?:\\b(?:888API|BOTSD|boyesir|1Route|Vipprompt) )?\\bHTTP (\\d{3})\\b(?: ?\\[[^\\]]*\\])?(?: [A-Za-z_]+(?=:))?:? ?");
    private static final Pattern REQUEST_ID = Pattern.compile("\\s*\\(?request id:? [\\w-]+\\)?", Pattern.CASE_INSENSITIVE);

    private static final Pattern DOWNLOAD = Pattern.compile("Tải file lỗi|Link tải|DOWNLOAD_FAILED");
    private static final Pattern NO_NET = Pattern.compile("ConnectException|ConnectTimeout|UnknownHost|UnresolvedAddress|NoRouteToHost|refused|"
            + "HTTP connect timed out|SSLHandshake", Pattern.CASE_INSENSITIVE);
    private static final Pattern CUT = Pattern.compile("header parser|connection reset|EOF|SocketException|timed out|TimeoutException|GOAWAY|"
            + "ClosedChannel|closed|broken pipe|SSLException|Lỗi mạng", Pattern.CASE_INSENSITIVE);
    private static final Pattern SERVER = Pattern.compile("\\bHTTP 5\\d\\d\\b|InternalServiceError|ServiceUnavailable|Bad Gateway|Internal Server Error",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DISK = Pattern.compile("not enough space|no space left|FileSystemException|AccessDeniedException", Pattern.CASE_INSENSITIVE);
    private static final Pattern INTERNAL = Pattern.compile("\\b(?:java|javax|jakarta|org|com|ark|sun)\\.[\\w.]+(?:Exception|Error)\\b|could not execute|"
            + "SQL statement|\\b\\w+(?:Exception|Error): ");

    /** Ghi trước lời nhà cung cấp khi họ báo chính việc đó hỏng (không phải lỗi đường truyền). */
    public static final String JOB_FAILED = "Bên cung cấp báo tạo hỏng: ";
    private static final Pattern FAILED_JOB = Pattern.compile(JOB_FAILED + "|không thành công: (?:failed|expired|cancelled)|boyesir báo lỗi: ");
    private static final Pattern JOB_TEXT = Pattern.compile("^.*?(?:" + FAILED_JOB.pattern() + ")(?: – )?(?:\\w+: )?", Pattern.DOTALL);

    private PlainError() {}

    /**
     * @param what  "clip" / "ảnh" / "video"
     * @param retry app còn tự thử lại
     * @return null nếu câu gốc vốn đã dễ hiểu
     */
    public static Text of(String raw, Sent sent, String what, boolean retry) {
        if (raw == null || raw.isBlank()) return null;
        if (FAILED_JOB.matcher(raw).find()) {
            String why = clean(JOB_TEXT.matcher(raw).replaceFirst(""));
            return new Text("Bên cung cấp tạo hỏng " + what + " này", (retry ? "App tự tạo lại, không cần bấm gì."
                    : "Lỗi ở phía họ, không phải do mạng hay máy bạn. Bấm “Tạo lại”; vẫn hỏng thì sửa prompt hoặc đổi model.") + (why.isBlank() ? "" : " Lý do họ báo: " + why));
        }
        String title = title(raw);
        if (title == null) return null;
        String reason = HTTP.matcher(raw).find() && !SERVER.matcher(raw).find() && !DOWNLOAD.matcher(raw).find() ? " Lý do họ báo: " + clean(raw) : "";
        return new Text(title, (retry ? "App tự thử lại, không cần bấm gì. " : "") + next(sent, what, retry, !reason.isEmpty()) + reason);
    }

    private static String title(String raw) {
        if (DISK.matcher(raw).find()) return "Không ghi được file vào máy (ổ đĩa đầy hoặc bị chặn)";
        if (DOWNLOAD.matcher(raw).find()) return "Chưa tải được kết quả về máy";
        if (!HTTP.matcher(raw).find() && NO_NET.matcher(raw).find()) return "Không nối được tới máy chủ, có thể đang mất mạng";
        if (SERVER.matcher(raw).find()) return "Máy chủ bên cung cấp đang lỗi";
        if (CUT.matcher(raw).find()) return "Đứt kết nối giữa chừng";
        if (HTTP.matcher(raw).find()) return "Bên cung cấp từ chối yêu cầu";
        if (INTERNAL.matcher(raw).find()) return "App gặp lỗi khi xử lý";
        return null;
    }

    private static String next(Sent sent, String what, boolean retry, boolean refused) {
        if (sent == null) return refused ? "Kiểm tra lại thông tin vừa nhập." : "Kiểm tra mạng rồi thử lại sau ít phút.";
        String name = Character.toUpperCase(what.charAt(0)) + what.substring(1);
        return switch (sent) {
            case NO -> name + " chưa được tạo, chưa tốn tiền." + (retry ? "" : refused ? " Sửa theo lý do bên dưới rồi bấm “Tạo lại”."
                    : what.equals("clip") ? " Kiểm tra mạng rồi bấm “Chạy lại clip lỗi”." : " Kiểm tra mạng rồi tạo lại.");
            case MAYBE -> "Chưa chắc bên kia đã nhận, có thể đã tính tiền. Xem lịch sử bên đó trước khi tạo lại.";
            case YES -> name + " đã gửi, app giữ mã nên không mất thêm tiền." + (retry ? "" : what.equals("clip")
                    ? " Bấm “Lấy tiếp” để nhận video." : what.equals("ảnh") ? " Bấm “Tạo lại” để lấy tiếp đúng ảnh đó." : " Xem trang Task video để tải về.");
        };
    }

    /** Bỏ mã HTTP và mã yêu cầu khỏi câu vốn đã có nội dung. */
    public static String clean(String raw) {
        return raw == null ? null : REQUEST_ID.matcher(HTTP.matcher(raw).replaceAll("")).replaceAll("").strip();
    }
}
