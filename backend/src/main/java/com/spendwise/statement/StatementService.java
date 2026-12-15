package com.spendwise.statement;

import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.notification.AlertService;
import com.spendwise.report.UpcomingService;
import com.spendwise.statement.StatementRequests.Row;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Imports statement lines that the user has reviewed. The statement file itself never reaches the server. */
@Service
@RequiredArgsConstructor
class StatementService {
    /** A payment made late at night can appear on the bank statement a day later. */
    private static final int DAYS_APART = 1;

    private final TransactionRepository transactions;
    private final AlertService alerts;
    private final UpcomingService upcoming;
    private final AppTime time;

    record Match(String kind, String title, Instant date) {
    }

    record Checked(String category, Match duplicate) {
    }

    record Result(int imported, int skipped) {
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    private List<Transaction> nearby(Long userId, List<Row> rows) {
        LocalDate first = time.dateOf(rows.stream().map(Row::date).min(Comparator.naturalOrder()).orElseThrow());
        LocalDate last = time.dateOf(rows.stream().map(Row::date).max(Comparator.naturalOrder()).orElseThrow());
        return transactions.between(userId, time.startOf(first.minusDays(DAYS_APART)), time.startOf(last.plusDays(DAYS_APART + 1)));
    }

    private static boolean sameMoney(Row r, Transaction t) {
        return r.type().equals(t.getType()) && Money.scale(r.amount()).compareTo(t.getAmount()) == 0;
    }

    private static boolean sameReference(Row r, Transaction t) {
        return r.reference() != null && r.reference().equalsIgnoreCase(t.getBankRef()) && sameMoney(r, t);
    }

    /** Suggests a category and looks for an existing match for each line. Saves nothing. */
    @Transactional(readOnly = true)
    public List<Checked> check(Long userId, List<Row> rows) {
        Map<String, String> chosenBefore = new HashMap<>();
        Set<String> titles = rows.stream().map(r -> lower(r.title())).collect(Collectors.toSet());
        transactions.withTitles(userId, titles).forEach(t -> chosenBefore.put(t.getType() + "|" + lower(t.getTitle()), t.getCategory()));

        Match[] found = match(rows, nearby(userId, rows));
        List<Checked> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            String text = r.title() + " " + Objects.requireNonNullElse(r.description(), "");
            String category = chosenBefore.getOrDefault(r.type() + "|" + lower(r.title()), CategoryGuess.of(r.type(), text));
            out.add(new Checked(category, found[i]));
        }
        return out;
    }

    /** The category used last time for this name, or a guess from its words. */
    @Transactional(readOnly = true)
    public String suggest(Long userId, String type, String title, String text) {
        return transactions.withTitles(userId, Set.of(lower(title))).stream().filter(t -> type.equals(t.getType())).reduce((x, y) -> y)
                .map(Transaction::getCategory).orElseGet(() -> CategoryGuess.of(type, text));
    }

    /** Each saved transaction can explain only one line, so two equal payments on one day stay two payments. */
    private Match[] match(List<Row> rows, List<Transaction> existing) {
        Match[] found = new Match[rows.size()];
        Set<Long> used = new HashSet<>();
        for (int i = 0; i < found.length; i++) {
            Row r = rows.get(i);
            found[i] = existing.stream().filter(t -> !used.contains(t.getId()) && sameReference(r, t)).findFirst().map(t -> take(t, "same", used)).orElse(null);
        }
        for (int apart = 0; apart <= DAYS_APART; apart++) {
            for (int i = 0; i < found.length; i++) {
                if (found[i] != null) continue;
                Row r = rows.get(i);
                int days = apart;
                found[i] = existing.stream()
                        .filter(t -> !used.contains(t.getId()) && sameMoney(r, t) && (r.reference() == null || t.getBankRef() == null)
                                && Math.abs(time.daysBetween(t.getOccurredAt(), r.date())) == days)
                        .findFirst().map(t -> take(t, "similar", used)).orElse(null);
            }
        }
        return found;
    }

    private static Match take(Transaction t, String kind, Set<Long> used) {
        used.add(t.getId());
        return new Match(kind, t.getTitle(), t.getOccurredAt());
    }

    /** All or nothing. A line whose bank reference was already imported is skipped, so a repeated request is harmless. */
    @Transactional
    public Result save(Long userId, List<Row> rows) {
        List<Transaction> known = new ArrayList<>(nearby(userId, rows));
        List<Transaction> added = new ArrayList<>();
        for (Row r : rows) {
            if (known.stream().anyMatch(t -> sameReference(r, t))) continue;
            Transaction t = new Transaction();
            t.setUserId(userId);
            t.setTitle(r.title());
            t.setAmount(Money.scale(r.amount()));
            t.setType(r.type());
            t.setCategory(r.category());
            t.setOccurredAt(r.date());
            t.setPaymentMethod(Objects.requireNonNullElse(r.paymentMethod(), "Other"));
            t.setDescription(Objects.requireNonNullElse(r.description(), ""));
            t.setBankRef(r.reference());
            added.add(t);
            if (r.reference() != null) known.add(t);
        }
        transactions.saveAllAndFlush(added);
        added.stream().sorted(Comparator.comparing(Transaction::getOccurredAt)).forEach(t -> upcoming.settle(userId, t));

        // One budget check per category and month, not one per line.
        Set<String> checked = new HashSet<>();
        for (Transaction t : added) {
            LocalDate d = time.dateOf(t.getOccurredAt());
            if ("expense".equals(t.getType()) && checked.add(lower(t.getCategory()) + d.getYear() + "-" + d.getMonthValue())) {
                alerts.checkBudget(userId, t.getCategory(), t.getOccurredAt());
            }
        }
        return new Result(added.size(), rows.size() - added.size());
    }
}
