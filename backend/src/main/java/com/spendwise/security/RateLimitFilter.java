package com.spendwise.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory request limits. Run several servers behind a load balancer? Move these counters to Redis. */
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {
    private static final Set<String> AUTH_PATHS = Set.of("/api/auth/login", "/api/auth/register", "/api/auth/change-password");
    private static final Duration QUARTER = Duration.ofMinutes(15);
    private static final Duration HOUR = Duration.ofHours(1);

    private final ErrorWriter errors;
    private final ClientIp clientIp;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private record Window(long expiresAt, int count) {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String path = req.getRequestURI();
        String ip = clientIp.of(req);
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String who = a != null && a.getPrincipal() instanceof AuthUser u ? "user" + u.id() : ip;
        boolean post = "POST".equals(req.getMethod());

        boolean allowed = hit("api:" + ip, QUARTER) <= 600
                && !(post && path.equals("/api/ai/chat") && hit("ai:" + who, HOUR) > 40)
                && !(post && path.startsWith("/api/live/in/") && hit("live:" + ip, HOUR) > 120)
                && !(post && (path.equals("/api/receipts/scan") || path.endsWith("/receipt")) && hit("upload:" + who, HOUR) > 30);
        // Only failed attempts count here, so normal use never locks anyone out.
        boolean auth = AUTH_PATHS.contains(path);
        if (!allowed || (auth && count("auth:" + ip) >= 20)) {
            errors.write(res, 429, "RATE_LIMITED", "Too many requests. Please wait a moment and try again.");
            return;
        }
        chain.doFilter(req, res);
        if (auth && res.getStatus() >= 400) hit("auth:" + ip, QUARTER);
    }

    private int hit(String key, Duration length) {
        long now = System.currentTimeMillis();
        if (windows.size() > 10_000) windows.values().removeIf(w -> w.expiresAt() <= now);
        return windows.compute(key, (k, w) -> w == null || w.expiresAt() <= now ? new Window(now + length.toMillis(), 1) : new Window(w.expiresAt(), w.count() + 1)).count();
    }

    private int count(String key) {
        Window w = windows.get(key);
        return w == null || w.expiresAt() <= System.currentTimeMillis() ? 0 : w.count();
    }
}
