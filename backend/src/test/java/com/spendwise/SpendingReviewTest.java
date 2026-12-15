package com.spendwise;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class SpendingReviewTest extends ApiTest {
    /** Well before this month, like a statement from a few months ago. */
    private final LocalDate start = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusMonths(6).withDayOfMonth(1);

    private void oldStatement() throws Exception {
        me.addTransaction("Acme Salary", 40000, "income", "Salary", start);
        for (int i = 0; i < 5; i++) me.addTransaction("Swiggy", 1000, "expense", "Food", start.plusDays(2 + i * 3L));
        me.addTransaction("Netflix", 649, "expense", "Entertainment", start.plusDays(4));
        me.addTransaction("Netflix", 649, "expense", "Entertainment", start.plusDays(4).plusMonths(1));
        me.addTransaction("SMS Charges", 59, "expense", "Bills", start.plusDays(6));
        me.addTransaction("Cash withdrawal", 5000, "expense", "Other Expenses", start.plusDays(7));
        me.addTransaction("Asha", 6000, "expense", "Other Expenses", start.plusDays(8));
        for (int m = 0; m < 2; m++) me.addTransaction("Ravi", 8000, "expense", "Rent", start.plusDays(1).plusMonths(m));
    }

    @Test
    void anOldStatementStillGivesAdvice() throws Exception {
        oldStatement();
        Res r = me.get("/api/ai/review");
        assertThat(r.status()).as(r.body()).isEqualTo(200);
        assertThat(r.<String>get("data.from")).isEqualTo(start.toString());
        assertThat(r.num("data.totals.totalExpense")).isEqualTo(33357);
        assertThat(r.<String>get("data.payees[0].name")).isEqualTo("Ravi");
        assertThat(r.<Object>get("data.advice[*].title").toString()).contains("% of your income", "Cut back on Food first", "1 payment repeats every month",
                "You paid Swiggy 5 times", "in charges", "taken out as cash", "Sort your 1 uncategorised payment\"");
        assertThat(r.body()).contains("would have saved about ₹500");
    }

    @Test
    void chosenDatesLimitTheReview() throws Exception {
        oldStatement();
        Res r = me.get("/api/ai/review?from=" + start + "&to=" + start.plusDays(2));
        assertThat(r.num("data.totals.totalExpense")).isEqualTo(9000);
        assertThat(r.<String>get("data.to")).isEqualTo(start.plusDays(2).toString());
        assertThat(me.get("/api/ai/review?from=nonsense").status()).isEqualTo(422);
        assertThat(me.get("/api/ai/review?from=2025-02-01&to=2025-01-01").status()).isEqualTo(422);
    }

    @Test
    void spendingMoreThanIncomeIsCalledOut() throws Exception {
        me.addTransaction("Pay", 1000, "income", "Salary", start);
        me.addTransaction("Phone", 1500, "expense", "Shopping", start);
        assertThat(me.get("/api/ai/review").<String>get("data.advice[0].message")).contains("short by ₹500");
    }

    @Test
    void newAndOtherUsersSeeNothing() throws Exception {
        oldStatement();
        Res r = register("Other User").get("/api/ai/review");
        assertThat(r.<Object>get("data.from")).isNull();
        assertThat(r.<Integer>get("data.advice.length()")).isZero();
        assertThat(new Client().get("/api/ai/review").status()).isEqualTo(401);
    }

    @Test
    void theAssistantAnswersFromAnOldStatementInsteadOfSayingZero() throws Exception {
        oldStatement();
        String answer = me.post("/api/ai/chat", "{\"message\":\"Where am I spending too much?\"}").get("data.answer");
        assertThat(answer).contains("₹33,357", "Food", "What to do");
    }

    @Test
    void theAssistantUsesLastMonthsStatementWhenThisMonthIsEmpty() throws Exception {
        LocalDate lastMonth = LocalDate.now(ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).minusDays(1);
        me.addTransaction("Swiggy", 1200, "expense", "Food", lastMonth);
        assertThat(me.post("/api/ai/chat", "{\"message\":\"Where am I spending too much?\"}").<String>get("data.answer")).contains("₹1,200", "Cut back on Food first");
    }
}
