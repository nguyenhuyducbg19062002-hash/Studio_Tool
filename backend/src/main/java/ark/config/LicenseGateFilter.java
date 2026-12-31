package ark.config;

import java.io.IOException;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import ark.service.LicenseService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cổng đăng nhập App Manager: chặn mọi lệnh nghiệp vụ /api/** khi máy chưa có quyền dùng app (chưa đăng nhập / bị khóa /
 * gỡ máy / bỏ quyền), dựa vào {@link LicenseService#allowedCached()} (không gọi mạng trong từng request).
 * <p>
 * Luôn cho qua (để màn đăng nhập hoạt động và vỏ desktop sống / tự cập nhật được, kể cả khi chưa có quyền):
 * <ul>
 * <li>mọi thứ không phải /api/ (index.html, /assets/… → tải được màn đăng nhập);</li>
 * <li>/api/v1/license/* — đăng nhập, đổi mật khẩu, kiểm trạng thái (frontend dùng baseURL /api/v1);</li>
 * <li>/api/v1/app/* — vỏ desktop: ping, heartbeat, closing, quit (trình cài yêu cầu thoát), update (xem / tải / cài bản mới).</li>
 * </ul>
 * Mirror cổng của PAM Studio (WebConfig.licenseGate), đặt thành filter @Component riêng theo nếp của repo này
 * (LocalOriginFilter, NoCacheIndexFilter, ListCacheResetFilter đều là OncePerRequestFilter riêng).
 */
@Component
public class LicenseGateFilter extends OncePerRequestFilter {
    private final LicenseService license;

    public LicenseGateFilter(LicenseService license) {
        this.license = license;
    }

    /** Đường luôn mở, kể cả khi chưa đăng nhập. */
    static boolean openPath(String p) {
        if (!p.startsWith("/api/")) return true;                 // index.html, assets… → tải màn đăng nhập
        return p.startsWith("/api/v1/license/") || p.startsWith("/api/v1/app/") || p.equals("/api/v1/app");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return openPath(req.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (!license.allowedCached()) {
            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"ok\":false,\"code\":\"NEED_LICENSE\",\"error\":\"Cần đăng nhập tài khoản được cấp để dùng app.\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
