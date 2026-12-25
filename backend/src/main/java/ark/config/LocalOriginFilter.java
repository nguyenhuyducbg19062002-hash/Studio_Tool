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
 */
@Component
public class LocalOriginFilter extends OncePerRequestFilter {
    static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    static final Set<String> LOCAL_HOSTS = Set.of("127.0.0.1", "localhost", "[::1]", "::1");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || SAFE_METHODS.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!allowed(request.getHeader("Origin"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"Lệnh gửi từ trang web khác bị chặn\"}");
            return;
        }
        chain.doFilter(request, response);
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
