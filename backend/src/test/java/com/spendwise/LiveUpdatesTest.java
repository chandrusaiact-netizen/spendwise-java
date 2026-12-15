package com.spendwise;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class LiveUpdatesTest extends ApiTest {
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    private static String sms(int amount, String payee, String ref) {
        return "A/c *1234 debited Rs. " + amount + ".00 to " + payee + ". UPI:" + ref + ". Not you? SMS BLOCK";
    }

    /** The phone sends no cookies and no CSRF header. */
    private Res phone(String link, String text) throws Exception {
        return new Client().send(MockMvcRequestBuilders.post(link).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"" + text + "\"}"));
    }

    private String connect() throws Exception {
        Res r = me.post("/api/live/link", "{}");
        assertThat(r.status()).as(r.body()).isEqualTo(201);
        return r.get("data.path");
    }

    private int saved() throws Exception {
        return ((Number) me.get("/api/transactions").get("data.length()")).intValue();
    }

    @Test
    void aBankMessageIsSavedOnceAndShowsToday() throws Exception {
        String link = connect();
        Res r = phone(link, sms(250, "SWIGGY", "634912345678"));
        assertThat(r.status()).as(r.body()).isEqualTo(200);
        assertThat(r.<String>get("data.result")).isEqualTo("saved");
        assertThat(phone(link, sms(250, "SWIGGY", "634912345678")).<String>get("data.result")).isEqualTo("duplicate");
        assertThat(saved()).isEqualTo(1);
        assertThat(me.get("/api/transactions").<String>get("data[0].category")).isEqualTo("Food");
        assertThat(me.get("/api/dashboard/summary?period=month").num("data.totalExpenses")).isEqualTo(250);
        Res status = me.get("/api/live");
        assertThat(status.<String>get("data.lastResult")).isEqualTo("₹250 paid · Swiggy");
        assertThat(status.<String>get("data.lastTransactionId")).isNotNull();
    }

    @Test
    void twoEqualPaymentsWithDifferentReferencesAreBothSaved() throws Exception {
        String link = connect();
        phone(link, sms(20, "TEA STALL", "634912345671"));
        phone(link, sms(20, "TEA STALL", "634912345672"));
        assertThat(saved()).isEqualTo(2);
    }

    @Test
    void plainTextTestsAndOtherMessagesSaveNothing() throws Exception {
        String link = connect();
        assertThat(phone(link, "test").<String>get("data.result")).isEqualTo("connected");
        assertThat(phone(link, "123456 is your OTP for Rs 5 to be debited from A/c XX1234").<String>get("data.result")).isEqualTo("ignored");
        Res plain = new Client().send(MockMvcRequestBuilders.post(link).contentType(MediaType.TEXT_PLAIN).content(""));
        assertThat(plain.<String>get("data.result")).isEqualTo("connected");
        assertThat(saved()).isZero();
        assertThat(me.get("/api/live").<String>get("data.lastResult")).doesNotContain("123456");
    }

    @Test
    void oldAndRemovedLinksStopWorkingAndTheLinkCannotReadAnything() throws Exception {
        String old = connect();
        String link = connect();
        assertThat(phone(old, "test").status()).isEqualTo(404);
        assertThat(new Client().get(link).status()).isEqualTo(401);
        assertThat(new Client().get("/api/live").status()).isEqualTo(401);
        assertThat(me.delete("/api/live/link").status()).isEqualTo(200);
        assertThat(phone(link, "test").status()).isEqualTo(404);
    }

    @Test
    void monthlyPaymentsAreExpectedNextAndDisappearOncePaidOrTracked() throws Exception {
        LocalDate last = today.minusDays(20);
        me.addTransaction("Netflix", 649, "expense", "Entertainment", last.minusMonths(1));
        me.addTransaction("Netflix", 649, "expense", "Entertainment", last);
        me.addTransaction("Swiggy", 300, "expense", "Food", last);
        Res r = me.get("/api/dashboard/upcoming?days=30");
        assertThat(r.<Integer>get("data.items.length()")).isEqualTo(1);
        assertThat(r.<String>get("data.items[0].name")).isEqualTo("Netflix");
        assertThat(r.<String>get("data.items[0].date")).isEqualTo(last.plusMonths(1).toString());
        assertThat(r.num("data.total")).isEqualTo(649);

        String sub = "{\"name\":\"Netflix\",\"amount\":649,\"billingCycle\":\"monthly\",\"category\":\"Entertainment\",\"nextPaymentDate\":\"%s\",\"startDate\":\"%s\",\"status\":\"%s\"}";
        String id = me.post("/api/subscriptions", sub.formatted(today, last, "active")).get("data._id");
        assertThat(me.get("/api/dashboard/upcoming").<String>get("data.items[0].subscriptionId")).isEqualTo(id);

        phone(connect(), sms(649, "NETFLIX COM", "634912345679"));
        assertThat(me.get("/api/subscriptions").<String>get("data[0].nextPaymentDate")).startsWith(today.plusMonths(1).toString());

        me.put("/api/subscriptions/" + id, "{\"status\":\"cancelled\"}");
        assertThat(me.get("/api/dashboard/upcoming").<Integer>get("data.items.length()")).isZero();
    }
}
