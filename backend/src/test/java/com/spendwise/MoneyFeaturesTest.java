package com.spendwise;

import com.spendwise.ai.AiProvider.Message;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MoneyFeaturesTest extends ApiTest {
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private final ArgumentCaptor<List<Message>> sent = ArgumentCaptor.captor();

    @Test
    void transactionsCanBeAddedSearchedEditedAndDeleted() throws Exception {
        String id = me.addTransaction("Lunch 100% veg", 250.5, "expense", "Food", today);
        me.addTransaction("Salary", 30000, "income", "Salary", today);
        assertThat(me.get("/api/transactions?search=100%25").<Integer>get("meta.total")).isEqualTo(1);
        assertThat(me.get("/api/transactions?search=1_0").<Integer>get("meta.total")).isZero();
        assertThat(me.get("/api/transactions?sortBy=amount&order=asc&limit=1").<String>get("data[0].title")).isEqualTo("Lunch 100% veg");
        assertThat(me.put("/api/transactions/" + id, "{\"amount\":300}").num("data.amount")).isEqualTo(300);
        assertThat(me.delete("/api/transactions/" + id).status()).isEqualTo(200);
        assertThat(me.get("/api/transactions/" + id).status()).isEqualTo(404);
    }

    @Test
    void invalidTransactionsAreRejected() throws Exception {
        for (String bad : new String[]{"{}", "{\"title\":\"x\",\"amount\":-5,\"type\":\"expense\",\"category\":\"Food\",\"date\":\"2026-01-01\"}",
                "{\"title\":\"x\",\"amount\":5,\"type\":\"gift\",\"category\":\"Food\",\"date\":\"2026-01-01\"}", "{\"title\":\"x\",\"amount\":5,\"type\":\"expense\",\"category\":\"Food\",\"date\":\"2026-13-45\"}"}) {
            assertThat(me.post("/api/transactions", bad).status()).as(bad).isEqualTo(422);
        }
    }

    @Test
    void usersCannotReachEachOthersData() throws Exception {
        String id = me.addTransaction("Private", 99, "expense", "Food", today);
        Client other = register("Other User");
        assertThat(other.get("/api/transactions/" + id).status()).isEqualTo(404);
        assertThat(other.put("/api/transactions/" + id, "{\"amount\":1}").status()).isEqualTo(404);
        assertThat(other.delete("/api/transactions/" + id).status()).isEqualTo(404);
        assertThat(other.get("/api/transactions").<Integer>get("meta.total")).isZero();
        // A userId sent by the client is ignored.
        String myId = me.get("/api/auth/me").get("data.user._id");
        Res r = other.post("/api/transactions", "{\"userId\":\"%s\",\"title\":\"x\",\"amount\":1,\"type\":\"expense\",\"category\":\"Food\",\"date\":\"%s\"}".formatted(myId, today));
        assertThat(r.<String>get("data.userId")).isNotEqualTo(myId);
    }

    @Test
    void budgetsTrackSpendingAndAlertOnce() throws Exception {
        String budget = "{\"category\":\"Food\",\"limit\":1000,\"month\":%d,\"year\":%d}".formatted(today.getMonthValue(), today.getYear());
        assertThat(me.post("/api/budgets", budget).status()).isEqualTo(201);
        assertThat(me.post("/api/budgets", budget).status()).isEqualTo(409);
        me.addTransaction("Groceries", 800, "expense", "Food", today);
        me.addTransaction("Tea", 10, "expense", "Food", today);
        Res b = me.get("/api/budgets");
        assertThat(b.num("data[0].spent")).isEqualTo(810);
        assertThat(b.<String>get("data[0].level")).isEqualTo("approaching");
        assertThat(me.get("/api/notifications").<Integer>get("meta.total")).isEqualTo(1);
        me.addTransaction("Dinner", 300, "expense", "Food", today);
        assertThat(me.get("/api/notifications").<String>get("data[0].type")).isEqualTo("budget_exceeded");
    }

    @Test
    void dashboardAddsUpOnlyThisUsersRecords() throws Exception {
        me.addTransaction("Salary", 30000, "income", "Salary", today);
        me.addTransaction("Food", 5000.25, "expense", "Food", today);
        Res s = me.get("/api/dashboard/summary?period=month");
        assertThat(s.num("data.totalBalance")).isEqualTo(24999.75);
        assertThat(s.num("data.totalExpenses")).isEqualTo(5000.25);
        assertThat(me.get("/api/dashboard/charts?period=month").num("data.expenseCategories[0].percentage")).isEqualTo(100);
        assertThat(me.get("/api/reports/monthly").<List<?>>get("data.months")).hasSize(12);
    }

    @Test
    void payingASubscriptionRecordsAnExpenseAndMovesTheDate() throws Exception {
        Res s = me.post("/api/subscriptions", """
                {"name":"Netflix","amount":199,"billingCycle":"monthly","category":"Entertainment","nextPaymentDate":"2026-01-31","startDate":"2025-01-31"}""");
        Res paid = me.post("/api/subscriptions/" + s.get("data._id") + "/mark-paid", null);
        assertThat(paid.<String>get("data.subscription.nextPaymentDate")).startsWith("2026-02-28");
        assertThat(paid.num("data.transaction.amount")).isEqualTo(199);
        assertThat(me.get("/api/subscriptions").num("meta.monthlyTotal")).isEqualTo(199);
    }

    @Test
    void goalsCountContributionsAndAnnounceMilestones() throws Exception {
        String id = me.post("/api/goals", "{\"name\":\"Laptop\",\"targetAmount\":1000,\"targetDate\":\"%s\"}".formatted(today.plusDays(100))).get("data._id");
        me.post("/api/goals/" + id + "/contributions", "{\"amount\":600}");
        Res g = me.get("/api/goals");
        assertThat(g.num("data[0].progress")).isEqualTo(60);
        assertThat(g.<List<Integer>>get("data[0].milestonesNotified")).containsExactly(25, 50);
        assertThat(me.get("/api/notifications").<Integer>get("meta.total")).isEqualTo(1);
        assertThat(me.put("/api/goals/" + id, "{\"name\":\"New laptop\"}").<String>get("data.targetDate")).isNotNull();
        assertThat(me.put("/api/goals/" + id, "{\"targetDate\":null}").<Object>get("data.targetDate")).isNull();
        assertThat(me.get("/api/progress").<Integer>get("data.earnedBadges")).isEqualTo(1);
    }

    @Test
    void receiptsAreNeverSavedBeforeTheUserConfirms() throws Exception {
        byte[] png = HexFormat.of().parseHex("89504e470d0a1a0a0000000d49484452");
        Res scan = me.send(MockMvcRequestBuilders.multipart("/api/receipts/scan").file(new MockMultipartFile("receipt", "../../evil.png", "image/png", png))
                .param("text", "FRESH MART\nDate: 14/03/2026\nRice 120.00\nGrand Total 301.36").param("confidence", "88"));
        assertThat(scan.<String>get("data.status")).isEqualTo("needs_review");
        assertThat(scan.num("data.extractedData.total")).isEqualTo(301.36);
        assertThat(me.get("/api/transactions").<Integer>get("meta.total")).isZero();

        String url = "/api/receipts/" + scan.get("data._id");
        String confirm = "{\"title\":\"Fresh Mart\",\"amount\":301.36,\"category\":\"Food\",\"date\":\"2026-03-14\"}";
        assertThat(me.post(url + "/confirm", confirm).status()).isEqualTo(201);
        assertThat(me.post(url + "/confirm", confirm).status()).isEqualTo(409);
        assertThat(me.get(url + "/image").raw().getContentAsByteArray()).isEqualTo(png);
        assertThat(register("Other User").get(url + "/image").status()).isEqualTo(404);

        Res fake = me.send(MockMvcRequestBuilders.multipart("/api/receipts/scan").file(new MockMultipartFile("receipt", "x.png", "image/png", "not a png".getBytes())).param("text", "x"));
        assertThat(fake.status()).isEqualTo(400);
    }

    @Test
    void csvExportCannotRunSpreadsheetFormulas() throws Exception {
        me.addTransaction("=HYPERLINK(1)", 10, "expense", "Food", today);
        Res r = me.get("/api/reports/export");
        assertThat(r.body()).contains("'=HYPERLINK(1)").startsWith("﻿Date,Title");
    }

    @Test
    void assistantSendsNoPersonalDetailsAndFallsBackWhenAiFails() throws Exception {
        Client secret = register("Secret Name");
        secret.addTransaction("Books", 500, "expense", "Education", today);
        when(provider.isConfigured()).thenReturn(true);
        when(provider.complete(anyList())).thenThrow(new IllegalStateException("down"));
        Res r = secret.post("/api/ai/chat", "{\"message\":\"How much did I spend this month?\"}");
        assertThat(r.<String>get("data.source")).isEqualTo("local");
        assertThat(r.<String>get("data.notice")).contains("unavailable");
        assertThat(r.<String>get("data.answer")).contains("₹500");
        verify(provider).complete(sent.capture());
        String all = sent.getValue().toString();
        assertThat(all).contains("Education").doesNotContain("Secret Name", secret.email, "userId", "_id");
    }

    @Test
    void assistantReturnsTheAiAnswer() throws Exception {
        when(provider.isConfigured()).thenReturn(true);
        when(provider.complete(anyList())).thenReturn("Actual: you spent ₹500.");
        Res r = me.post("/api/ai/chat", "{\"message\":\"hi\"}");
        assertThat(r.<String>get("data.source")).isEqualTo("openai");
        assertThat(r.<String>get("data.answer")).isEqualTo("Actual: you spent ₹500.");
    }
}
