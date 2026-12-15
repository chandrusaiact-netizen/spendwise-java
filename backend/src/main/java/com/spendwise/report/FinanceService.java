package com.spendwise.report;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.budget.Budget;
import com.spendwise.budget.BudgetRepository;
import com.spendwise.common.AppTime;
import com.spendwise.common.Categories;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.goal.SavingsGoalRepository;
import com.spendwise.subscription.Subscription;
import com.spendwise.subscription.SubscriptionRepository;
import com.spendwise.transaction.TransactionRepository;
import com.spendwise.transaction.TransactionRepository.Entry;
import com.spendwise.transaction.TransactionRepository.GroupTotal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static com.spendwise.common.Money.round2;

/** Every figure shown in SpendWise is calculated here from the logged-in user's own rows. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FinanceService {
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);

    private final TransactionRepository transactions;
    private final BudgetRepository budgets;
    private final SubscriptionRepository subscriptions;
    private final SavingsGoalRepository goals;
    private final AppTime time;

    public record Totals(double totalIncome, double totalExpense, double netSavings, double savingsRate, long transactionCount) {
    }

    public record Change(Double income, Double expenses, Double savings) {
    }

    public record Summary(double totalBalance, double totalIncome, double totalExpenses, double totalSavings, double savingsRate,
                          long transactionCount, double goalsSaved, DateRange range, Change change) {
    }

    public record CategoryTotal(String category, double total, long count, double percentage) {
    }

    public record Bucket(String key, String label, double income, double expense, double net) {
    }

    public record Trend(String granularity, List<Bucket> buckets) {
    }

    public record MonthRow(String month, String label, double income, double expense, double savings, double savingsRate, double cumulativeBalance) {
    }

    public record YearReport(int year, double openingBalance, List<MonthRow> months) {
    }

    public record BudgetStatus(@JsonProperty("_id") String id, String userId, String category, double limit, int month, int year,
                               double spent, double remaining, double percentage, String level) {
    }

    public record UpcomingPayment(@JsonProperty("_id") String id, String name, BigDecimal amount, String billingCycle, String category,
                                  Instant nextPaymentDate, Instant startDate, String status, String description, int daysUntil, boolean overdue) {
    }

    public record SubscriptionSummary(int activeCount, double monthlyTotal, double yearlyTotal, List<UpcomingPayment> upcoming) {
    }

    private static Totals totals(List<GroupTotal> rows) {
        double income = 0;
        double expense = 0;
        long count = 0;
        for (GroupTotal r : rows) {
            if ("income".equals(r.name())) income = Money.d(r.total());
            else expense = Money.d(r.total());
            count += r.count();
        }
        double net = round2(income - expense);
        return new Totals(round2(income), round2(expense), net, income > 0 ? round2(net / income * 100) : 0, count);
    }

    public Totals totals(Long userId, DateRange r) {
        return totals(transactions.totalsByType(userId, r.start(), r.end()));
    }

    /** All income minus all expenses ever recorded. */
    public double balance(Long userId) {
        return totals(transactions.totalsByType(userId)).netSavings();
    }

    public double balanceAsOf(Long userId, Instant end) {
        return totals(transactions.totalsByType(userId, Instant.EPOCH, end)).netSavings();
    }

    public static Double percentChange(double current, double previous) {
        if (previous == 0) return current == 0 ? 0.0 : null;
        return round2((current - previous) / previous * 100);
    }

    public Summary summary(Long userId, DateRange range) {
        Totals now = totals(userId, range);
        Totals before = totals(userId, time.previous(range));
        double saved = goals.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().mapToDouble(g -> Money.d(g.getCurrentAmount())).sum();
        return new Summary(balanceAsOf(userId, range.end()), now.totalIncome(), now.totalExpense(), now.netSavings(), now.savingsRate(),
                now.transactionCount(), round2(saved), range,
                new Change(percentChange(now.totalIncome(), before.totalIncome()), percentChange(now.totalExpense(), before.totalExpense()),
                        percentChange(now.netSavings(), before.netSavings())));
    }

    public List<CategoryTotal> categories(Long userId, DateRange r, String type) {
        List<GroupTotal> rows = transactions.totalsByCategory(userId, type, r.start(), r.end());
        double all = rows.stream().mapToDouble(x -> Money.d(x.total())).sum();
        return rows.stream().map(x -> new CategoryTotal(x.name(), round2(Money.d(x.total())), x.count(), all > 0 ? round2(Money.d(x.total()) / all * 100) : 0)).toList();
    }

    /** Daily points for ranges up to about two months, monthly points otherwise. Empty days are filled with zeros. */
    public Trend trend(Long userId, DateRange r) {
        LocalDate first = time.dateOf(r.start());
        LocalDate end = time.dateOf(r.end());
        boolean daily = time.daysBetween(r.start(), r.end()) <= 62;

        Map<String, BigDecimal[]> sums = new HashMap<>();
        for (Entry e : transactions.entries(userId, r.start(), r.end())) {
            LocalDate d = time.dateOf(e.at());
            BigDecimal[] s = sums.computeIfAbsent(daily ? d.toString() : YearMonth.from(d).toString(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            int i = "income".equals(e.type()) ? 0 : 1;
            s[i] = s[i].add(e.amount());
        }

        List<Bucket> out = new ArrayList<>();
        if (daily) {
            // Don't draw empty future days for a period that is still running.
            LocalDate tomorrow = time.today().plusDays(1);
            LocalDate last = end.isAfter(tomorrow) && tomorrow.isAfter(first) ? tomorrow : end;
            for (LocalDate d = first; d.isBefore(last); d = d.plusDays(1)) out.add(bucket(d.toString(), DAY_LABEL.format(d), sums));
        } else {
            for (LocalDate d = first.withDayOfMonth(1); d.isBefore(end); d = d.plusMonths(1)) out.add(bucket(YearMonth.from(d).toString(), MONTH_LABEL.format(d), sums));
        }
        return new Trend(daily ? "day" : "month", out);
    }

    private static Bucket bucket(String key, String label, Map<String, BigDecimal[]> sums) {
        BigDecimal[] s = sums.get(key);
        double income = s == null ? 0 : round2(Money.d(s[0]));
        double expense = s == null ? 0 : round2(Money.d(s[1]));
        return new Bucket(key, label, income, expense, round2(income - expense));
    }

    /** Twelve months of a year with a running balance. */
    public YearReport year(Long userId, int year) {
        DateRange range = time.year(year);
        double opening = balanceAsOf(userId, range.start());
        double running = opening;
        List<MonthRow> rows = new ArrayList<>();
        for (Bucket b : trend(userId, range).buckets()) {
            running = round2(running + b.net());
            rows.add(new MonthRow(b.key(), b.label(), b.income(), b.expense(), b.net(), b.income() > 0 ? round2(b.net() / b.income() * 100) : 0, running));
        }
        return new YearReport(year, opening, rows);
    }

    private static String level(double pct) {
        return pct >= 100 ? "exceeded" : pct >= 90 ? "warning" : pct >= 75 ? "approaching" : "ok";
    }

    /** Budgets of one month with what was really spent against each. */
    public List<BudgetStatus> budgetStatus(Long userId, int month, int year) {
        List<Budget> list = budgets.findByUserIdAndBudgetMonthAndBudgetYearOrderByCategory(userId, month, year);
        if (list.isEmpty()) return List.of();
        DateRange r = time.month(year, month);
        Map<String, Double> spent = transactions.totalsByCategory(userId, "expense", r.start(), r.end()).stream()
                .collect(Collectors.toMap(x -> x.name().toLowerCase(Locale.ROOT), x -> Money.d(x.total()), Double::sum));
        return list.stream().map(b -> {
            double s = round2(spent.getOrDefault(b.getCategory().toLowerCase(Locale.ROOT), 0.0));
            double limit = Money.d(b.getLimitAmount());
            double pct = round2(s / limit * 100);
            return new BudgetStatus(String.valueOf(b.getId()), String.valueOf(userId), b.getCategory(), limit, month, year, s, round2(limit - s), pct, level(pct));
        }).toList();
    }

    public SubscriptionSummary subscriptionSummary(Long userId, int withinDays) {
        List<Subscription> active = subscriptions.findByUserIdAndStatusOrderByNextPaymentDate(userId, "active");
        Instant today = time.startOf(time.today());
        Instant horizon = time.startOf(time.today().plusDays(withinDays + 1L));
        double monthly = round2(active.stream().mapToDouble(s -> Money.d(s.getAmount()) * Categories.MONTHLY_FACTOR.get(s.getBillingCycle())).sum());
        return new SubscriptionSummary(active.size(), monthly, round2(monthly * 12), active.stream().filter(s -> s.getNextPaymentDate().isBefore(horizon))
                .map(s -> new UpcomingPayment(String.valueOf(s.getId()), s.getName(), s.getAmount(), s.getBillingCycle(), s.getCategory(), s.getNextPaymentDate(),
                        s.getStartDate(), s.getStatus(), s.getDescription(), time.daysBetween(today, s.getNextPaymentDate()), s.getNextPaymentDate().isBefore(today)))
                .toList());
    }
}
