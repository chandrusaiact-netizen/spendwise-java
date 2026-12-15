package com.spendwise.security;

import com.spendwise.user.UserRepository;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** Reads the access-token cookie and, if it is valid, marks the request as logged in. */
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    static final String ERROR_CODE = "sw.auth.error";
    private final JwtService jwt;
    private final UserRepository users;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String token = AuthCookies.read(req, AuthCookies.ACCESS);
        if (token != null) {
            try {
                Long id = jwt.verifyAccess(token);
                if (users.existsById(id)) {
                    SecurityContext ctx = SecurityContextHolder.createEmptyContext();
                    ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new AuthUser(id), null, List.of()));
                    SecurityContextHolder.setContext(ctx);
                }
            } catch (ExpiredJwtException e) {
                req.setAttribute(ERROR_CODE, "TOKEN_EXPIRED");
            } catch (JwtException | IllegalArgumentException e) {
                req.setAttribute(ERROR_CODE, "INVALID_TOKEN");
            }
        }
        chain.doFilter(req, res);
    }
}
