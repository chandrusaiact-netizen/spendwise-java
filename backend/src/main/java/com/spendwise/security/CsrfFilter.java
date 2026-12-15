package com.spendwise.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

/**
 * Double-submit CSRF protection: every change must send the sw_csrf cookie's value back in the
 * X-CSRF-Token header. Another site can trigger a request but cannot read the cookie to copy it.
 */
@RequiredArgsConstructor
public class CsrfFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");
    private final ErrorWriter errors;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        // The phone link carries its own secret and ignores cookies, so another site gains nothing by calling it.
        if (!SAFE.contains(req.getMethod()) && !req.getRequestURI().startsWith("/api/live/in/")) {
            String cookie = AuthCookies.read(req, AuthCookies.CSRF);
            String header = req.getHeader("X-CSRF-Token");
            if (cookie == null || header == null
                    || !MessageDigest.isEqual(cookie.getBytes(StandardCharsets.UTF_8), header.getBytes(StandardCharsets.UTF_8))) {
                errors.write(res, 403, "CSRF_INVALID", "Invalid or missing CSRF token. Refresh the page and try again.");
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
