package com.spendwise.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;

/**
 * The visitor's address, for rate limits. Behind Netlify every request arrives from Netlify, so the address
 * it reports is used, but only when its signature (x-nf-sign) is valid. Otherwise anyone could fake one.
 */
public class ClientIp {
    private final JwtParser parser;

    public ClientIp(String secret) {
        parser = secret == null || secret.isBlank() ? null
                : Jwts.parser().verifyWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).requireIssuer("netlify").build();
    }

    public String of(HttpServletRequest req) {
        String signature = req.getHeader("x-nf-sign");
        String reported = req.getHeader("x-nf-client-connection-ip");
        if (parser != null && signature != null && reported != null) {
            try {
                parser.parseSignedClaims(signature);
                return reported;
            } catch (JwtException | IllegalArgumentException e) {
                // Not from Netlify: use the connection's own address.
            }
        }
        return req.getRemoteAddr();
    }
}
