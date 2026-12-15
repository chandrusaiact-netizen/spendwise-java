package com.spendwise.ai;

import com.spendwise.ai.LocalAdvisor.Insight;
import com.spendwise.common.ApiException;
import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.CategoryTotal;
import com.spendwise.report.FinanceService.Totals;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.spendwise.common.Money.format;
import static com.spendwise.common.Money.num;
import static com.spendwise.common.Money.round2;

/**
 * Advice for any period, such as the dates of an imported bank statement. Everything is calculated from
 * the user's own rows. Without dates it looks at the latest 90 days that have transactions, so an older
 * statement still gives advice.
 */
@Service
@RequiredArgsConstructor
public class SpendingReview {
    private static final int DEFAULT_DAYS = 90;
    private static final double SMALL = 200;
    /** Cutting these is rarely a quick choice. */
    private static final Set<String> FIXED = Set.of("Rent", "Other Expenses", "Healthcare", "Education");
    private static final Pattern CHARGES = Pattern.compile("\\b(charges?|chrgs?|chgs?|fees?|penalty|fine|min(imum)? bal(ance)?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CASH = Pattern.compile("cash withdrawal|\\batm\\b", Pattern.CASE_INSENSITIVE);

    private final TransactionRepository transactions;
    private final FinanceService finance;
    private final AppTime time;

    public record Payee(String name, double total, int count) {
    }

    public record Review(String from, String to, Totals totals, List<CategoryTotal> categories, List<Payee> payees, List<Insight> advice) {
    }

    @Transactional(readOnly = true)
    public Review review(Long userId, String from, String to) {
        Instant f = time.parseQuery("from", from);
        Instant t = time.parseQuery("to", to);
        Instant latest = transactions.lastDate(userId);
        if (latest == null) return new Review(null, null, new Totals(0, 0, 0, 0, 0), List.of(), List.of(), List.of());

        LocalDate end = time.dateOf(t != null ? t : latest);
        LocalDate start = f != null ? time.dateOf(f) : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) throw ApiException.invalid("from", "The start date must be before the end date");
        DateRange range = time.days(start, end.plusDays(1), null);
        List<Transaction> rows = transactions.between(userId, range.start(), range.end());
        if (f == null && !rows.isEmpty()) start = time.dateOf(rows.getFirst().getOccurredAt());

        List<Transaction> spent = rows.stream().filter(x -> "expense".equals(x.getType())).toList();
        Totals totals = finance.totals(userId, range);
        List<CategoryTotal> categories = finance.categories(userId, range, "expense");
        Map<String, List<Transaction>> byPayee = spent.stream().collect(Collectors.groupingBy(x -> x.getTitle().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList()));
        List<Payee> payees = byPayee.values().stream().map(l -> new Payee(l.getFirst().getTitle(), sum(l), l.size()))
                .sorted(Comparator.comparingDouble(Payee::total).reversed()).limit(5).toList();
        return new Review(start.toString(), end.toString(), totals, categories, payees, advice(totals, categories, spent, byPayee));
    }

    private static double sum(List<Transaction> l) {
        return round2(l.stream().mapToDouble(x -> Money.d(x.getAmount())).sum());
    }

    private static List<Transaction> matching(List<Transaction> l, Pattern p) {
        return l.stream().filter(x -> p.matcher(x.getTitle() + " " + x.getDescription()).find()).toList();
    }

    private static String times(int n) {
        return n == 1 ? "once" : n + " times";
    }

    private List<Insight> advice(Totals t, List<CategoryTotal> categories, List<Transaction> spent, Map<String, List<Transaction>> byPayee) {
        List<Insight> out = new ArrayList<>();
        double income = t.totalIncome();
        double expense = t.totalExpense();

        if (income > 0 && t.netSavings() < 0) {
            out.add(new Insight("negative", "savings", "You spent more than you received",
                    format(expense) + " went out and " + format(income) + " came in, so you were short by " + format(-t.netSavings()) + ". Start with the biggest category below."));
        } else if (income > 0 && t.savingsRate() < 20) {
            out.add(new Insight("warning", "savings", "You kept " + num(t.savingsRate()) + "% of your income",
                    "That is " + format(t.netSavings()) + ". A common target is 20%, which would be " + format(income * 0.2) + ": " + format(income * 0.2 - t.netSavings()) + " more."));
        } else if (income > 0) {
            out.add(new Insight("positive", "savings", "You kept " + num(t.savingsRate()) + "% of your income",
                    format(t.netSavings()) + " was left after spending. Move some of it to a savings goal before it gets spent."));
        }

        categories.stream().filter(c -> !FIXED.contains(c.category()) && c.percentage() >= 10).findFirst().ifPresent(c ->
                out.add(new Insight("warning", "reduce", "Cut back on " + c.category() + " first",
                        format(c.total()) + " went on it, " + num(c.percentage()) + "% of your spending. Spending 10% less would have saved about " + format(c.total() * 0.1) + " (estimate).")));

        // Cash and bank charges have their own advice below.
        Map<String, List<Transaction>> shops = new LinkedHashMap<>(byPayee);
        shops.values().removeIf(l -> !matching(l, CASH).isEmpty() || !matching(l, CHARGES).isEmpty());

        List<List<Transaction>> monthly = shops.values().stream().filter(l -> !"Rent".equals(l.getLast().getCategory()) && looksMonthly(l)).toList();
        if (!monthly.isEmpty()) {
            String names = monthly.stream().limit(3).map(l -> l.getLast().getTitle() + " (" + format(Money.d(l.getLast().getAmount())) + ")").collect(Collectors.joining(", "));
            double each = monthly.stream().mapToDouble(l -> Money.d(l.getLast().getAmount())).sum();
            out.add(new Insight("neutral", "recurring", monthly.size() == 1 ? "1 payment repeats every month" : monthly.size() + " payments repeat every month",
                    monthly.size() == 1 ? names + ". Add it to Subscriptions for a reminder, or stop it if you don't use it."
                            : names + (monthly.size() > 3 ? " and more" : "") + ". Together about " + format(each) + " a month. Add them to Subscriptions for reminders, and stop any you don't use."));
        }

        shops.values().stream().filter(l -> l.size() >= 4 && !monthly.contains(l)).max(Comparator.comparingInt(List::size)).ifPresent(l ->
                out.add(new Insight("neutral", "frequent", "You paid " + l.getFirst().getTitle() + " " + times(l.size()),
                        format(sum(l)) + " in total, about " + format(sum(l) / l.size()) + " each time. Skipping one in four would have saved about " + format(sum(l) / 4) + " (estimate).")));

        List<Transaction> small = spent.stream().filter(x -> Money.d(x.getAmount()) <= SMALL).toList();
        if (small.size() >= 8 && sum(small) >= expense * 0.03) {
            out.add(new Insight("neutral", "small", "Small payments add up", small.size() + " payments of " + format(SMALL) + " or less came to " + format(sum(small)) + "."));
        }

        List<Transaction> charges = matching(spent, CHARGES);
        if (!charges.isEmpty()) {
            out.add(new Insight("negative", "charges", "You paid " + format(sum(charges)) + " in charges",
                    "Charged " + times(charges.size()) + ", including \"" + charges.getFirst().getTitle() + "\". Ask your bank what it was for and how to avoid it."));
        }

        List<Transaction> cash = matching(spent, CASH);
        if (!cash.isEmpty() && sum(cash) >= expense * 0.1) {
            out.add(new Insight("neutral", "cash", format(sum(cash)) + " was taken out as cash",
                    "That is " + num(round2(sum(cash) / expense * 100)) + "% of your spending, and the statement can't show what it was used for. Note down bigger cash payments."));
        }

        List<Transaction> unsorted = spent.stream().filter(x -> "Other Expenses".equals(x.getCategory()) && !cash.contains(x)).toList();
        if (!unsorted.isEmpty() && sum(unsorted) >= expense * 0.15) {
            out.add(new Insight("neutral", "sort", "Sort your " + unsorted.size() + " uncategorised payment" + (unsorted.size() == 1 ? "" : "s"),
                    format(sum(unsorted)) + " is still under Other Expenses. Choose a category for these and the advice gets more accurate. SpendWise remembers your choice for next time."));
        }
        return out;
    }

    /** Once a month, in at least two months, for nearly the same amount. */
    private boolean looksMonthly(List<Transaction> l) {
        if (l.size() < 2) return false;
        Set<YearMonth> months = l.stream().map(x -> YearMonth.from(time.dateOf(x.getOccurredAt()))).collect(Collectors.toSet());
        double min = l.stream().mapToDouble(x -> Money.d(x.getAmount())).min().orElse(0);
        double max = l.stream().mapToDouble(x -> Money.d(x.getAmount())).max().orElse(0);
        if (months.size() != l.size() || max > min * 1.1) return false;
        for (int i = 1; i < l.size(); i++) {
            int gap = time.daysBetween(l.get(i - 1).getOccurredAt(), l.get(i).getOccurredAt());
            if (gap < 25 || gap > 36) return false;
        }
        return true;
    }
}
