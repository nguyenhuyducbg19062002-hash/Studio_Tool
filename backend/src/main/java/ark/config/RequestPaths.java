package ark.config;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.web.util.UriUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Đường dẫn đã chuẩn hóa cho các bộ lọc (02/01/2027). Trước đây bộ lọc so {@code getRequestURI()} thô, còn Spring chọn controller
 * theo đường dẫn đã giải mã → cùng một trang mà viết khác thì bộ lọc không nhận ra. Đường dẫn viết không chuẩn (có {@code ;},
 * {@code ..}, {@code //}…) luôn bị coi là /api/ và không bao giờ là đường mở.
 */
final class RequestPaths {
    private RequestPaths() {}

    /** Đường dẫn máy chủ dùng để chọn servlet: đã giải mã, bỏ tham số ;, gộp .. */
    static String of(HttpServletRequest req) {
        String info = req.getPathInfo();
        return req.getServletPath() + (info == null ? "" : info);
    }

    /** Dòng yêu cầu chỉ khác đường dẫn chuẩn ở phần mã hóa ký tự (vd tên file có dấu). */
    static boolean canonical(HttpServletRequest req) {
        try {
            return UriUtils.decode(req.getRequestURI(), StandardCharsets.UTF_8).equals(of(req));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean isApi(HttpServletRequest req) {
        String p = of(req).toLowerCase(Locale.ROOT);
        return !canonical(req) || p.equals("/api") || p.startsWith("/api/");
    }

    /** Đường dẫn viết đúng chuẩn và nằm dưới {@code prefix} (kết thúc bằng /). */
    static boolean under(HttpServletRequest req, String prefix) {
        return canonical(req) && of(req).startsWith(prefix);
    }
}
