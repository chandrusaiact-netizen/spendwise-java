package com.spendwise;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthTest extends ApiTest {

    private String login(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    @Test
    void tokensAreHttpOnlyAndPasswordIsNeverReturned() throws Exception {
        assertThat(me.cookies.get("sw_access").isHttpOnly()).isTrue();
        assertThat(me.cookies.get("sw_refresh").isHttpOnly()).isTrue();
        Res r = me.get("/api/auth/me");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().toLowerCase()).doesNotContain("password", "$2a$", "token");
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        Res wrong = me.post("/api/auth/login", login(me.email, "Wrong123!"));
        Res unknown = me.post("/api/auth/login", login("nobody@example.com", "Wrong123!"));
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(wrong.body()).isEqualTo(unknown.body());
        assertThat(me.post("/api/auth/login", login(me.email.toUpperCase(), PASSWORD)).status()).isEqualTo(200);
    }

    @Test
    void rejectsDuplicateEmailAndWeakInput() throws Exception {
        String body = "{\"name\":\"Copy\",\"email\":\"%s\",\"password\":\"Passw0rd!\",\"confirmPassword\":\"Passw0rd!\"}";
        assertThat(me.post("/api/auth/register", body.formatted(me.email)).status()).isEqualTo(409);
        assertThat(me.post("/api/auth/register", "{\"name\":\"x\",\"email\":\"bad\",\"password\":\"short\",\"confirmPassword\":\"no\"}").status()).isEqualTo(422);
    }

    @Test
    void protectedRoutesNeedALogin() throws Exception {
        Client guest = new Client();
        for (String url : new String[]{"/api/transactions", "/api/budgets", "/api/goals", "/api/subscriptions", "/api/receipts", "/api/progress", "/api/ai/insights", "/api/dashboard/summary", "/api/reports/export"}) {
            Res r = guest.get(url);
            assertThat(r.status()).as(url).isEqualTo(401);
            assertThat(r.<Boolean>get("success")).isFalse();
        }
    }

    @Test
    void changesNeedACsrfToken() throws Exception {
        me.cookies.remove("sw_csrf");
        Res r = me.post("/api/transactions", "{}");
        assertThat(r.status()).isEqualTo(403);
        assertThat(r.<String>get("error.code")).isEqualTo("CSRF_INVALID");
    }

    @Test
    void reusingAnOldRefreshTokenRevokesTheWholeLogin() throws Exception {
        Cookie stolen = me.cookies.get("sw_refresh");
        assertThat(me.post("/api/auth/refresh", null).status()).isEqualTo(200);
        Cookie current = me.cookies.get("sw_refresh");
        assertThat(current.getValue()).isNotEqualTo(stolen.getValue());

        me.cookies.put("sw_refresh", stolen);
        assertThat(me.post("/api/auth/refresh", null).status()).isEqualTo(401);
        me.cookies.put("sw_refresh", current);
        assertThat(me.post("/api/auth/refresh", null).status()).isEqualTo(401);
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        Cookie refresh = me.cookies.get("sw_refresh");
        assertThat(me.post("/api/auth/logout", null).status()).isEqualTo(200);
        assertThat(me.get("/api/auth/me").status()).isEqualTo(401);
        me.cookies.put("sw_refresh", refresh);
        assertThat(me.post("/api/auth/refresh", null).status()).isEqualTo(401);
    }

    @Test
    void changingPasswordSignsOutOtherDevicesOnly() throws Exception {
        Client phone = new Client();
        phone.get("/api/auth/csrf");
        phone.post("/api/auth/login", login(me.email, PASSWORD));
        assertThat(me.put("/api/auth/change-password", "{\"currentPassword\":\"nope12345\",\"newPassword\":\"NewPass12\",\"confirmPassword\":\"NewPass12\"}").status()).isEqualTo(400);
        assertThat(me.put("/api/auth/change-password", "{\"currentPassword\":\"%s\",\"newPassword\":\"NewPass12\",\"confirmPassword\":\"NewPass12\"}".formatted(PASSWORD)).status()).isEqualTo(200);
        assertThat(phone.post("/api/auth/refresh", null).status()).isEqualTo(401);
        assertThat(me.post("/api/auth/refresh", null).status()).isEqualTo(200);
    }

    @Test
    void onboardingKeepsUnsentAnswersAndClearsNullOnes() throws Exception {
        assertThat(me.get("/api/auth/me").<Boolean>get("data.user.onboardingCompleted")).isFalse();
        me.put("/api/auth/onboarding", "{\"monthlyIncome\":35000,\"monthlySavingsTarget\":12500,\"topSpendCategories\":[\"Food\"],\"primaryGoal\":\"buy\"}");
        Res r = me.put("/api/auth/profile", "{\"financialProfile\":{\"monthlySavingsTarget\":null}}");
        assertThat(r.<Boolean>get("data.user.onboardingCompleted")).isTrue();
        assertThat(r.num("data.user.financialProfile.monthlyIncome")).isEqualTo(35000);
        assertThat(r.<Object>get("data.user.financialProfile.monthlySavingsTarget")).isNull();
    }
}
