package com.spendwise.security;

import com.spendwise.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Signs and verifies the short-lived access token and the longer-lived refresh token (separate keys). */
@Service
public class JwtService {
    private static final String ISSUER = "spendwise";
    private final SecretKey accessKey;
    private final SecretKey refreshKey;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public JwtService(AppProperties props) {
        accessKey = key("JWT_ACCESS_SECRET", props.jwtAccessSecret());
        refreshKey = key("JWT_REFRESH_SECRET", props.jwtRefreshSecret());
        if (accessKey.equals(refreshKey)) throw new IllegalStateException("JWT_ACCESS_SECRET and JWT_REFRESH_SECRET must be different");
        accessTtl = Duration.ofMinutes(props.accessTokenMinutes());
        refreshTtl = Duration.ofDays(props.refreshTokenDays());
    }

    private static SecretKey key(String name, String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(name + " must be set to at least 32 characters. Run scripts/setup.sh or see backend/.env.example");
        }
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(Long userId, SecretKey key, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder().issuer(ISSUER).subject(String.valueOf(userId)).id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(ttl))).signWith(key).compact();
    }

    private static Long verify(String token, SecretKey key) {
        Claims c = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build().parseSignedClaims(token).getPayload();
        return Long.valueOf(c.getSubject());
    }

    public String signAccess(Long userId) {
        return sign(userId, accessKey, accessTtl);
    }

    public String signRefresh(Long userId) {
        return sign(userId, refreshKey, refreshTtl);
    }

    public Long verifyAccess(String token) {
        return verify(token, accessKey);
    }

    public Long verifyRefresh(String token) {
        return verify(token, refreshKey);
    }
}
