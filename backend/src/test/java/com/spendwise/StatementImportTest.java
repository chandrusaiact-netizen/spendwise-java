package com.spendwise;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class StatementImportTest extends ApiTest {
    private final LocalDate day = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(3);

    private static String row(String title, double amount, String type, LocalDate date, String category, String ref) {
        return "{\"title\":\"%s\",\"amount\":%s,\"type\":\"%s\",\"date\":\"%s\",\"category\":%s,\"paymentMethod\":\"UPI\",\"reference\":%s}"
                .formatted(title, amount, type, date, category == null ? "null" : "\"" + category + "\"", ref == null ? "null" : "\"" + ref + "\"");
    }

    private static String rows(String... rows) {
        return "{\"rows\":[" + String.join(",", rows) + "]}";
    }

    private int total(Client c) throws Exception {
        return c.get("/api/transactions").get("meta.total");
    }

    @Test
    void checkingSuggestsCategoriesAndSavesNothing() throws Exception {
        Res r = me.post("/api/statements/check", rows(row("Swiggy", 250, "expense", day, null, null), row("Nicola", 90, "expense", day, null, null),
                row("ACME Salary", 50000, "income", day, null, null)));
        assertThat(r.status()).as(r.body()).isEqualTo(200);
        assertThat(r.<String>get("data[0].category")).isEqualTo("Food");
        assertThat(r.<String>get("data[1].category")).isEqualTo("Other Expenses");
        assertThat(r.<String>get("data[2].category")).isEqualTo("Salary");
        assertThat(total(me)).isZero();
    }

    @Test
    void theCategoryChosenLastTimeIsSuggestedAgain() throws Exception {
        me.addTransaction("Ravi Kumar", 8000, "expense", "Rent", day.minusDays(40));
        assertThat(me.post("/api/statements/check", rows(row("RAVI KUMAR", 8000, "expense", day, null, null))).<String>get("data[0].category")).isEqualTo("Rent");
    }

    @Test
    void importedRowsCountEverywhereAndTheSameReferenceIsNeverSavedTwice() throws Exception {
        String body = rows(row("Swiggy", 250, "expense", day, "Food", "533512345678"), row("Salary", 50000, "income", day, "Salary", null));
        Res first = me.post("/api/statements/import", body);
        assertThat(first.status()).as(first.body()).isEqualTo(201);
        assertThat(first.num("data.imported")).isEqualTo(2);

        Res check = me.post("/api/statements/check", body);
        assertThat(check.<String>get("data[0].duplicate.kind")).isEqualTo("same");
        assertThat(check.<String>get("data[1].duplicate.kind")).isEqualTo("similar");

        Res again = me.post("/api/statements/import", rows(row("Swiggy", 250, "expense", day, "Food", "533512345678")));
        assertThat(again.num("data.imported")).isZero();
        assertThat(again.num("data.skipped")).isEqualTo(1);
        assertThat(total(me)).isEqualTo(2);
    }

    @Test
    void similarPaymentsAreMatchedOneToOne() throws Exception {
        me.addTransaction("Tea", 20, "expense", "Food", day);
        Res r = me.post("/api/statements/check", rows(row("Chai", 20, "expense", day.plusDays(1), null, null), row("Chai", 20, "expense", day, null, null),
                row("Refund", 20, "income", day, null, null)));
        assertThat(r.<Object>get("data[0].duplicate")).isNull();
        assertThat(r.<String>get("data[1].duplicate.title")).isEqualTo("Tea");
        assertThat(r.<Object>get("data[2].duplicate")).isNull();
    }

    @Test
    void differentBankReferencesAreDifferentPayments() throws Exception {
        me.post("/api/statements/import", rows(row("Tea", 20, "expense", day, "Food", "111111111111")));
        assertThat(me.post("/api/statements/check", rows(row("Tea", 20, "expense", day, null, "222222222222"))).<Object>get("data[0].duplicate")).isNull();
    }

    @Test
    void oneBadRowStopsTheWholeImport() throws Exception {
        assertThat(me.post("/api/statements/import", rows(row("Good", 10, "expense", day, "Food", null), row("Bad", -1, "expense", day, "Food", null))).status()).isEqualTo(422);
        assertThat(me.post("/api/statements/import", rows(row("No category", 10, "expense", day, null, null))).status()).isEqualTo(422);
        assertThat(me.post("/api/statements/import", "{\"rows\":[]}").status()).isEqualTo(422);
        String many = String.join(",", Collections.nCopies(1001, row("x", 1, "expense", day, "Food", null)));
        assertThat(me.post("/api/statements/import", "{\"rows\":[" + many + "]}").status()).isEqualTo(422);
        assertThat(total(me)).isZero();
    }

    @Test
    void importsArePrivateAndNeedALogin() throws Exception {
        String body = rows(row("Swiggy", 250, "expense", day, "Food", "533512345678"));
        me.post("/api/statements/import", body);
        Client other = register("Other User");
        assertThat(other.post("/api/statements/check", body).<Object>get("data[0].duplicate")).isNull();
        assertThat(other.post("/api/statements/import", body).num("data.imported")).isEqualTo(1);
        assertThat(total(me)).isEqualTo(1);
        Client guest = new Client();
        guest.get("/api/auth/csrf");
        assertThat(guest.post("/api/statements/import", body).status()).isEqualTo(401);
    }

    @Test
    void importingWarnsOnceAboutAnExceededBudget() throws Exception {
        assertThat(me.post("/api/budgets", "{\"category\":\"Food\",\"limit\":1000,\"month\":%d,\"year\":%d}".formatted(day.getMonthValue(), day.getYear())).status()).isEqualTo(201);
        me.post("/api/statements/import", rows(row("A", 700, "expense", day, "Food", null), row("B", 700, "expense", day, "Food", null)));
        assertThat(me.get("/api/notifications").body()).contains("Food budget");
    }
}
