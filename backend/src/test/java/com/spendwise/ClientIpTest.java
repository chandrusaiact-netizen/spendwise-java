package com.spendwise;

import com.spendwise.security.ClientIp;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpTest {
    private static final String SECRET = "test-proxy-secret-test-proxy-secret-1234";

    private String ip(String signingKey) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.1");
        req.addHeader("x-nf-client-connection-ip", "203.0.113.7");
        req.addHeader("x-nf-sign", Jwts.builder().issuer("netlify").signWith(Keys.hmacShaKeyFor(signingKey.getBytes()), Jwts.SIG.HS256).compact());
        return new ClientIp(SECRET).of(req);
    }

    @Test
    void trustsTheReportedAddressOnlyWithAValidSignature() {
        assertThat(ip(SECRET)).isEqualTo("203.0.113.7");
        assertThat(ip("someone-elses-secret-someone-elses-secret")).isEqualTo("10.0.0.1");
    }
}
