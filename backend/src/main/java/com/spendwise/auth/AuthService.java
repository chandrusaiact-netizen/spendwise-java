package com.spendwise.auth;

import com.spendwise.common.ApiException;
import com.spendwise.common.Money;
import com.spendwise.config.AppProperties;
import com.spendwise.security.JwtService;
import com.spendwise.user.User;
import com.spendwise.user.UserDto;
import com.spendwise.user.UserRepository;
import io.jsonwebtoken.JwtException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AppProperties props;
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository tokens, PasswordEncoder encoder, JwtService jwt, AppProperties props) {
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    public record Session(UserDto user, String accessToken, String refreshToken) {
    }

    @Transactional
    public Session register(AuthRequests.Register r, String userAgent) {
        if (!r.password().equals(r.confirmPassword())) throw ApiException.invalid("confirmPassword", "Passwords do not match");
        checkBytes("password", r.password());
        if (users.existsByEmail(r.email())) throw ApiException.conflict("An account with this email already exists");
        User u = new User();
        u.setName(r.name());
        u.setEmail(r.email());
        u.setPasswordHash(encoder.encode(r.password()));
        users.save(u);
        return issue(u, UUID.randomUUID().toString(), userAgent);
    }

    @Transactional
    public Session login(AuthRequests.Login r, String userAgent) {
        User u = users.findByEmail(r.email()).orElse(null);
        // Same work and same message for an unknown email and a wrong password, so accounts can't be discovered.
        boolean ok = encoder.matches(r.password(), u == null ? dummyHash : u.getPasswordHash());
        if (u == null || !ok) throw ApiException.unauthorized("Invalid email or password");
        return issue(u, UUID.randomUUID().toString(), userAgent);
    }

    private Session issue(User u, String family, String userAgent) {
        String refresh = jwt.signRefresh(u.getId());
        RefreshToken t = new RefreshToken();
        t.setUserId(u.getId());
        t.setTokenHash(hash(refresh));
        t.setFamily(family);
        t.setExpiresAt(Instant.now().plus(Duration.ofDays(props.refreshTokenDays())));
        t.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(300, userAgent.length())));
        tokens.save(t);
        return new Session(UserDto.of(u), jwt.signAccess(u.getId()), refresh);
    }

    /**
     * Swap a refresh token for a new pair. If a token that was already used comes back, it was
     * probably stolen, so every token from that login is revoked. That must survive the exception.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String token, String userAgent) {
        if (token == null) throw ApiException.unauthorized("No session");
        Long userId;
        try {
            userId = jwt.verifyRefresh(token);
        } catch (JwtException | IllegalArgumentException e) {
            throw ApiException.unauthorized("Session expired. Please log in again.");
        }
        RefreshToken stored = tokens.lockByHash(hash(token)).filter(t -> t.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.unauthorized("Invalid session"));
        if (stored.getRevokedAt() != null) {
            tokens.revokeFamily(stored.getFamily(), Instant.now());
            throw ApiException.unauthorized("Session was revoked. Please log in again.");
        }
        stored.setRevokedAt(Instant.now());
        User u = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
        return issue(u, stored.getFamily(), userAgent);
    }

    @Transactional
    public void logout(String token) {
        if (token != null) tokens.findByTokenHash(hash(token)).ifPresent(t -> t.setRevokedAt(Instant.now()));
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return UserDto.of(load(userId));
    }

    @Transactional
    public UserDto updateProfile(Long userId, AuthRequests.Profile r) {
        User u = load(userId);
        if (r.email() != null && !r.email().equals(u.getEmail())) {
            if (users.existsByEmail(r.email())) throw ApiException.conflict("That email is already in use");
            u.setEmail(r.email());
        }
        if (r.name() != null) u.setName(r.name());
        if (r.currency() != null) u.setCurrency(r.currency());
        AuthRequests.Preferences p = r.preferences();
        if (p != null) {
            if (p.theme() != null) u.setTheme(p.theme());
            if (p.emailReminders() != null) u.setEmailReminders(p.emailReminders());
            if (p.notifyBudgets() != null) u.setNotifyBudgets(p.notifyBudgets());
            if (p.notifySubscriptions() != null) u.setNotifySubscriptions(p.notifySubscriptions());
            if (p.notifyGoals() != null) u.setNotifyGoals(p.notifyGoals());
            if (p.voiceReplies() != null) u.setVoiceReplies(p.voiceReplies());
            if (p.voiceRate() != null) u.setVoiceRate(p.voiceRate());
        }
        if (r.financialProfile() != null) apply(u, r.financialProfile());
        return UserDto.of(users.saveAndFlush(u));
    }

    @Transactional
    public UserDto completeOnboarding(Long userId, AuthRequests.FinancialProfile r) {
        User u = load(userId);
        apply(u, r);
        u.setOnboardingCompleted(true);
        return UserDto.of(users.saveAndFlush(u));
    }

    private static void apply(User u, AuthRequests.FinancialProfile f) {
        if (f.getSent().contains("monthlyIncome")) u.setMonthlyIncome(Money.scale(f.getMonthlyIncome()));
        if (f.getSent().contains("monthlySavingsTarget")) u.setMonthlySavingsTarget(Money.scale(f.getMonthlySavingsTarget()));
        if (f.getSent().contains("primaryGoal")) u.setPrimaryGoal(f.getPrimaryGoal());
        if (f.getSent().contains("investingInterest")) u.setInvestingInterest(f.getInvestingInterest());
        if (f.getSent().contains("interactionMode")) u.setInteractionMode(f.getInteractionMode());
        if (f.getSent().contains("topSpendCategories")) {
            List<String> list = f.getTopSpendCategories() == null ? List.of() : f.getTopSpendCategories();
            u.setTopSpendCategories(new ArrayList<>(list.stream().map(String::trim).toList()));
        }
    }

    @Transactional
    public void changePassword(Long userId, AuthRequests.ChangePassword r, String currentRefreshToken) {
        if (!r.newPassword().equals(r.confirmPassword())) throw ApiException.invalid("confirmPassword", "Passwords do not match");
        if (r.newPassword().equals(r.currentPassword())) throw ApiException.invalid("newPassword", "New password must be different from the current one");
        checkBytes("newPassword", r.newPassword());
        User u = load(userId);
        if (!encoder.matches(r.currentPassword(), u.getPasswordHash())) throw ApiException.badRequest("Current password is incorrect", "currentPassword");
        u.setPasswordHash(encoder.encode(r.newPassword()));
        // Sign out every other device; keep this one.
        String keep = currentRefreshToken == null ? "" : tokens.findByTokenHash(hash(currentRefreshToken)).map(RefreshToken::getFamily).orElse("");
        tokens.revokeOthers(userId, keep, Instant.now());
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "${app.timezone}")
    @Transactional
    public void deleteExpiredTokens() {
        tokens.deleteExpired(Instant.now());
    }

    private User load(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
    }

    private static void checkBytes(String field, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.invalid(field, "Password is too long");
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
