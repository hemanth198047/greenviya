package com.greenviya.auth;

import com.greenviya.common.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Fixed-window limit per client address. In-memory, so it applies per application instance. */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private record Window(long minute, int count) {}
    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final int limit;

    public AuthRateLimitFilter(AppProperties props) { this.limit = props.security().authRequestsPerMinute(); }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        boolean unauthenticated = uri.startsWith("/api/v1/auth/") || uri.equals("/api/v1/iot/readings");
        return !unauthenticated || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long minute = System.currentTimeMillis() / 60_000;
        if (windows.size() > 10_000) windows.values().removeIf(w -> w.minute() != minute);
        // Sensors report often, so they are counted separately and allowed more.
        boolean sensor = req.getRequestURI().equals("/api/v1/iot/readings");
        Window w = windows.merge((sensor ? "iot " : "") + req.getRemoteAddr(), new Window(minute, 1),
                (old, one) -> old.minute() == minute ? new Window(minute, old.count() + 1) : one);
        if (w.count() > (sensor ? limit * 6 : limit)) {
            res.setStatus(429);
            res.setContentType("application/problem+json");
            res.getWriter().write("{\"status\":429,\"detail\":\"Too many attempts. Try again in a minute.\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
