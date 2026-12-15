package com.spendwise;

import com.spendwise.ai.LocalAdvisor;
import com.spendwise.common.Money;
import com.spendwise.progress.ProgressService;
import com.spendwise.progress.ProgressService.Streak;
import com.spendwise.report.ReportController;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CalculationTest {
    @Test
    void formatsIndianRupees() {
        assertThat(Money.format(1234567.5)).isEqualTo("₹12,34,567.50");
        assertThat(Money.format(999)).isEqualTo("₹999");
        assertThat(Money.format(-100000)).isEqualTo("-₹1,00,000");
    }

    @Test
    void readsAmountsFromQuestions() {
        assertThat(LocalAdvisor.parseAmount("can i afford ₹5,000?")).isEqualTo(5000);
        assertThat(LocalAdvisor.parseAmount("a 5k phone")).isEqualTo(5000);
        assertThat(LocalAdvisor.parseAmount("2 lakh car")).isEqualTo(200000);
        assertThat(LocalAdvisor.parseAmount("a phone")).isNull();
    }

    @Test
    void streakStopsAtOverspendingAndAtTheFirstDay() {
        LocalDate today = LocalDate.of(2026, 5, 10);
        Map<LocalDate, Double> spent = Map.of(today.minusDays(2), 900.0);
        assertThat(ProgressService.streak(spent, 500.0, today.minusDays(6), today)).isEqualTo(new Streak(2, 4));
        assertThat(ProgressService.streak(spent, null, today.minusDays(6), today)).isEqualTo(new Streak(0, 0));
    }

    @Test
    void csvCellsAreQuotedAndMadeSafe() {
        assertThat(ReportController.csvCell("a,\"b\"")).isEqualTo("\"a,\"\"b\"\"\"");
        assertThat(ReportController.csvCell("+1")).isEqualTo("'+1");
    }
}
