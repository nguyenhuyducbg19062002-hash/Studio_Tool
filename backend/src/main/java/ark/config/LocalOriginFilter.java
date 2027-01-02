package ark.config;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Chặn lệnh thay đổi dữ liệu gửi từ trang web lạ (25/12/2026). Backend chỉ nghe 127.0.0.1 nhưng trình duyệt vẫn cho một trang
 * bất kỳ gửi form POST tới http://127.0.0.1:18090 (CORS chỉ chặn đọc kết quả, không chặn gửi) → có thể bấm hộ "Chạy dự án"
 * (tốn tiền). Lệnh có Origin không phải máy này (localhost / 127.0.0.1 / ::1) thì bị từ chối; lệnh không có Origin (trình cài
 * đặt, curl, GET cùng trang) vẫn chạy.
 * <p>
 * Host (02/01/2027): mọi yêu cầu, kể cả GET, phải gọi bằng tên của chính máy này; tên miền lạ trỏ về 127.0.0.1 thì trình duyệt
 * coi là cùng trang nên Origin không chặn được.
 */
@Component
public class LocalOriginFilter extends OncePerRequestFilter {
    static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    static final Set<String> LOCAL_HOSTS = Set.of("127.0.0.1", "localhost", "[::1]");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!localHost(request.getHeader("Host"))) {
            refuse(response, "Địa chỉ truy cập không phải của máy này");
            return;
        }
        boolean command = RequestPaths.isApi(request) && !SAFE_METHODS.contains(request.getMethod());
        if (command && !allowed(request.getHeader("Origin"))) {
            refuse(response, "Lệnh gửi từ trang web khác bị chặn");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void refuse(HttpServletResponse response, String why) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"" + why + "\"}");
    }

    /** Host đúng dạng {@code tên[:cổng]} với tên là máy này. */
    static boolean localHost(String host) {
        return host != null && LOCAL_HOSTS.contains(host.replaceFirst(":\\d{1,5}$", "").toLowerCase(java.util.Locale.ROOT));
    }

    static boolean allowed(String origin) {
        if (origin == null || origin.isBlank()) return true;
        if ("null".equals(origin)) return false; // trang file:// / sandbox
        try {
            String host = URI.create(origin).getHost();
            return host != null && LOCAL_HOSTS.contains(host.toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
