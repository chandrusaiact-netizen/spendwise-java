package com.spendwise;

import com.jayway.jsonpath.JsonPath;
import com.spendwise.ai.AiProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Base class: real HTTP-style requests through security, validation, services and SQL. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ApiTest {
    static final String PASSWORD = "Passw0rd!";

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AiProvider provider;

    Client me;

    @BeforeEach
    void newUser() throws Exception {
        me = register("Test User");
    }

    record Res(int status, String body, MockHttpServletResponse raw) {
        <T> T get(String path) {
            return JsonPath.read(body, "$." + path);
        }

        double num(String path) {
            return ((Number) get(path)).doubleValue();
        }
    }

    /** Keeps cookies and sends the CSRF header, like the React app does. */
    class Client {
        final Map<String, Cookie> cookies = new LinkedHashMap<>();
        String email;

        Res send(HttpMethod method, String url, String json) throws Exception {
            var req = MockMvcRequestBuilders.request(method, URI.create(url));
            if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
            return send(req);
        }

        Res send(AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
            if (!cookies.isEmpty()) req.cookie(cookies.values().toArray(Cookie[]::new));
            if (cookies.containsKey("sw_csrf")) req.header("X-CSRF-Token", cookies.get("sw_csrf").getValue());
            MockHttpServletResponse res = mvc.perform(req).andReturn().getResponse();
            for (Cookie c : res.getCookies()) {
                if (c.getMaxAge() == 0) cookies.remove(c.getName());
                else cookies.put(c.getName(), c);
            }
            return new Res(res.getStatus(), res.getContentAsString(StandardCharsets.UTF_8), res);
        }

        Res get(String url) throws Exception {
            return send(HttpMethod.GET, url, null);
        }

        Res post(String url, String json) throws Exception {
            return send(HttpMethod.POST, url, json);
        }

        Res put(String url, String json) throws Exception {
            return send(HttpMethod.PUT, url, json);
        }

        Res delete(String url) throws Exception {
            return send(HttpMethod.DELETE, url, null);
        }

        String addTransaction(String title, double amount, String type, String category, Object date) throws Exception {
            Res r = post("/api/transactions", """
                    {"title":"%s","amount":%s,"type":"%s","category":"%s","date":"%s","paymentMethod":"UPI"}""".formatted(title, amount, type, category, date));
            if (r.status() != 201) throw new AssertionError(r.body());
            return r.get("data._id");
        }
    }

    Client register(String name) throws Exception {
        Client c = new Client();
        c.email = "user" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        c.get("/api/auth/csrf");
        Res r = c.post("/api/auth/register", """
                {"name":"%s","email":"%s","password":"%s","confirmPassword":"%s"}""".formatted(name, c.email, PASSWORD, PASSWORD));
        if (r.status() != 201) throw new AssertionError(r.body());
        return c;
    }
}
