package ark.config;

import java.io.IOException;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import ark.service.ScriptService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Người dùng sửa bất cứ gì (mọi lệnh /api/ không phải GET: nhập Excel, sửa clip, đổi cài đặt, duyệt ảnh…) → quên số đếm dự án
 * đã nhớ ({@link ScriptService#list()}), để danh sách dự án hiện đúng ngay, không chờ hết 15 giây nhớ.
 */
@Component
public class ListCacheResetFilter extends OncePerRequestFilter {
    private final ObjectProvider<ScriptService> scripts;

    public ListCacheResetFilter(ObjectProvider<ScriptService> scripts) {
        this.scripts = scripts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return "GET".equals(req.getMethod()) || "HEAD".equals(req.getMethod()) || "OPTIONS".equals(req.getMethod())
                || !req.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(req, res);
        } finally {
            ScriptService s = scripts.getIfAvailable();
            if (s != null) s.forgetListCache(null);
        }
    }
}
