package com.spendwise.auth;

import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.security.AuthCookies;
import com.spendwise.security.AuthUser;
import com.spendwise.user.UserDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
class AuthController {
    private final AuthService auth;
    private final AuthCookies cookies;

    record UserBody(UserDto user) {
    }

    record CsrfBody(String csrfToken) {
    }

    @GetMapping("/csrf")
    ApiResponse<CsrfBody> csrf(HttpServletRequest req, HttpServletResponse res) {
        String existing = AuthCookies.read(req, AuthCookies.CSRF);
        return ApiResponse.ok(new CsrfBody(existing != null ? existing : cookies.setCsrf(res)));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserBody> register(@Valid @RequestBody AuthRequests.Register body, HttpServletRequest req, HttpServletResponse res) {
        return ApiResponse.ok(start(auth.register(body, req.getHeader(HttpHeaders.USER_AGENT)), res), "Account created");
    }

    @PostMapping("/login")
    ApiResponse<UserBody> login(@Valid @RequestBody AuthRequests.Login body, HttpServletRequest req, HttpServletResponse res) {
        return ApiResponse.ok(start(auth.login(body, req.getHeader(HttpHeaders.USER_AGENT)), res), "Logged in");
    }

    private UserBody start(AuthService.Session s, HttpServletResponse res) {
        cookies.setTokens(res, s.accessToken(), s.refreshToken());
        cookies.setCsrf(res);
        return new UserBody(s.user());
    }

    @PostMapping("/refresh")
    ApiResponse<UserBody> refresh(HttpServletRequest req, HttpServletResponse res) {
        try {
            AuthService.Session s = auth.refresh(AuthCookies.read(req, AuthCookies.REFRESH), req.getHeader(HttpHeaders.USER_AGENT));
            cookies.setTokens(res, s.accessToken(), s.refreshToken());
            return ApiResponse.ok(new UserBody(s.user()));
        } catch (ApiException e) {
            cookies.clearTokens(res);
            throw e;
        }
    }

    @PostMapping("/logout")
    ApiResponse<Void> logout(HttpServletRequest req, HttpServletResponse res) {
        auth.logout(AuthCookies.read(req, AuthCookies.REFRESH));
        cookies.clearTokens(res);
        return ApiResponse.ok(null, "Logged out");
    }

    @GetMapping("/me")
    ApiResponse<UserBody> me(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(new UserBody(auth.me(me.id())));
    }

    @PutMapping("/profile")
    ApiResponse<UserBody> profile(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody AuthRequests.Profile body) {
        return ApiResponse.ok(new UserBody(auth.updateProfile(me.id(), body)), "Profile updated");
    }

    @PutMapping("/onboarding")
    ApiResponse<UserBody> onboarding(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody AuthRequests.FinancialProfile body) {
        return ApiResponse.ok(new UserBody(auth.completeOnboarding(me.id(), body)), "Your SpendWise is ready");
    }

    @PutMapping("/change-password")
    ApiResponse<Void> changePassword(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody AuthRequests.ChangePassword body, HttpServletRequest req) {
        auth.changePassword(me.id(), body, AuthCookies.read(req, AuthCookies.REFRESH));
        return ApiResponse.ok(null, "Password changed. Other devices have been signed out.");
    }
}
