package com.spendwise.report;

import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.subscription.Subscription;
import com.spendwise.subscription.SubscriptionRepository;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Payments that should come next: the user's subscriptions, plus monthly payments found in their transactions. */
@Service
@RequiredArgsConstructor
public class UpcomingService {
    private static final int LOOK_BACK_DAYS = 150;
    private static final int MATCH_DAYS = 7;
    private static final Set<String> EVERYDAY = Set.of("Food", "Shopping", "Transportation", "Travel");

    private final TransactionRepository transactions;
    private final SubscriptionRepository subscriptions;
    private final AppTime time;

    /** A found payment has no subscriptionId; its date and amount are estimates from past payments. */
    public record Item(String subscriptionId, String name, double amount, String category, LocalDate date, int daysUntil, LocalDate lastPaid, int timesSeen) {
    }

    public record Upcoming(int days, double total, List<Item> items) {
    }

    @Transactional(readOnly = true)
    public Upcoming upcoming(Long userId, int days) {
        LocalDate today = time.today();
        LocalDate last = today.plusDays(days);
        List<Subscription> tracked = subscriptions.findByUserIdOrderByStatusAscNextPaymentDateAsc(userId);
        List<Item> out = new ArrayList<>();
        for (Subscription s : tracked) {
            LocalDate due = time.dateOf(s.getNextPaymentDate());
            if ("active".equals(s.getStatus()) && !due.isAfter(last)) out.add(item(String.valueOf(s.getId()), s.getName(), Money.d(s.getAmount()), s.getCategory(), due, null, 0));
        }

        List<Transaction> rows = transactions.between(userId, time.startOf(today.minusDays(LOOK_BACK_DAYS)), time.startOf(today.plusDays(1)));
        LocalDate latest = rows.isEmpty() ? today : time.dateOf(rows.getLast().getOccurredAt());
        Collection<List<Transaction>> groups = rows.stream().filter(t -> "expense".equals(t.getType()) && !t.getTitle().equals("Cash withdrawal"))
                .collect(Collectors.groupingBy(t -> t.getTitle().toLowerCase(Locale.ROOT))).values();
        for (List<Transaction> g : groups) {
            Transaction t = g.getLast();
            // Any status counts, so a payment the user hid (saved as cancelled) stays hidden.
            // Two similar food or shopping payments a month apart are usually a coincidence.
            if (g.size() < (EVERYDAY.contains(t.getCategory()) ? 4 : 2)) continue;
            if (!looksMonthly(g, time) || tracked.stream().anyMatch(s -> sameName(s.getName(), t.getTitle()))) continue;
            LocalDate paid = time.dateOf(t.getOccurredAt());
            // A whole cycle was recorded without it, so it has probably stopped.
            if (latest.isAfter(paid.plusMonths(2).plusDays(5))) continue;
            LocalDate next = paid.plusMonths(1);
            for (int n = 2; next.isBefore(today); n++) next = paid.plusMonths(n);
            if (!next.isAfter(last)) out.add(item(null, t.getTitle(), Money.d(t.getAmount()), t.getCategory(), next, paid, g.size()));
        }
        out.sort(Comparator.comparing(Item::date).thenComparing(Item::name));
        return new Upcoming(days, Money.round2(out.stream().mapToDouble(Item::amount).sum()), out);
    }

    private Item item(String id, String name, double amount, String category, LocalDate date, LocalDate lastPaid, int seen) {
        return new Item(id, name, amount, category, date, time.daysBetween(time.now(), time.noon(date)), lastPaid, seen);
    }

    /** Once a month, in at least two months. The amount must stay close, except for bills such as electricity. */
    public static boolean looksMonthly(List<Transaction> l, AppTime time) {
        if (l.size() < 2) return false;
        Set<YearMonth> months = l.stream().map(x -> YearMonth.from(time.dateOf(x.getOccurredAt()))).collect(Collectors.toSet());
        double min = l.stream().mapToDouble(x -> Money.d(x.getAmount())).min().orElse(0);
        double max = l.stream().mapToDouble(x -> Money.d(x.getAmount())).max().orElse(0);
        double spread = "Bills".equals(l.getLast().getCategory()) ? 2 : 1.1;
        if (months.size() != l.size() || max > min * spread) return false;
        for (int i = 1; i < l.size(); i++) {
            int gap = time.daysBetween(l.get(i - 1).getOccurredAt(), l.get(i).getOccurredAt());
            if (gap < 25 || gap > 36) return false;
        }
        return true;
    }

    /** "Netflix" and "Netflix Com" are the same payee. */
    static boolean sameName(String a, String b) {
        String x = " " + words(a) + " ";
        String y = " " + words(b) + " ";
        return x.trim().length() >= 3 && y.trim().length() >= 3 && (x.contains(y) || y.contains(x));
    }

    private static String words(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** When a tracked payment arrives from the bank, move its due date on, as "Mark paid" would. */
    @Transactional
    public Optional<String> settle(Long userId, Transaction t) {
        if (!"expense".equals(t.getType())) return Optional.empty();
        double amount = Money.d(t.getAmount());
        Instant at = t.getOccurredAt();
        return subscriptions.findByUserIdAndStatusOrderByNextPaymentDate(userId, "active").stream()
                .filter(s -> sameName(s.getName(), t.getTitle()) && Math.abs(Money.d(s.getAmount()) - amount) <= amount * 0.1
                        && Math.abs(time.daysBetween(at, s.getNextPaymentDate())) <= ("weekly".equals(s.getBillingCycle()) ? 3 : MATCH_DAYS))
                .findFirst().map(s -> {
                    s.setNextPaymentDate(time.advance(s.getNextPaymentDate(), s.getBillingCycle()));
                    subscriptions.save(s);
                    return s.getName();
                });
    }
}
