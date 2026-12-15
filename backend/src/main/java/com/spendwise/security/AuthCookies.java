package com.spendwise.security;

import com.spendwise.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;

/** Tokens live in HttpOnly cookies, so page scripts can never read them. */
@Component
@RequiredArgsConstructor
public class AuthCookies {
    public static final String ACCESS = "sw_access";
    public static final String REFRESH = "sw_refresh";
    public static final String CSRF = "sw_csrf";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppProperties props;

    public static String read(HttpServletRequest req, String name) {
        Cookie c = WebUtils.getCookie(req, name);
        return c == null || c.getValue().isEmpty() ? null : c.getValue();
    }

    private void add(HttpServletResponse res, String name, String value, boolean httpOnly, String sameSite, String path, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(name, value).httpOnly(httpOnly).secure(props.secureCookies()).sameSite(sameSite).path(path);
        if (maxAge != null) b.maxAge(maxAge);
        res.addHeader(HttpHeaders.SET_COOKIE, b.build().toString());
    }

    public void setTokens(HttpServletResponse res, String access, String refresh) {
        add(res, ACCESS, access, true, "Lax", "/api", Duration.ofMinutes(props.accessTokenMinutes()));
        add(res, REFRESH, refresh, true, "Strict", "/api/auth", Duration.ofDays(props.refreshTokenDays()));
    }

    public void clearTokens(HttpServletResponse res) {
        add(res, ACCESS, "", true, "Lax", "/api", Duration.ZERO);
        add(res, REFRESH, "", true, "Strict", "/api/auth", Duration.ZERO);
    }

    /** Readable by our own page so it can echo the value in X-CSRF-Token; other sites cannot read it. */
    public String setCsrf(HttpServletResponse res) {
        byte[] b = new byte[24];
        RANDOM.nextBytes(b);
        String token = HexFormat.of().formatHex(b);
        add(res, CSRF, token, false, "Lax", "/", null);
        return token;
    }
}
