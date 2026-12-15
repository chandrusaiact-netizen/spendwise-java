package com.spendwise.seed;

import com.spendwise.budget.Budget;
import com.spendwise.budget.BudgetRepository;
import com.spendwise.common.AppTime;
import com.spendwise.goal.SavingsContribution;
import com.spendwise.goal.SavingsContributionRepository;
import com.spendwise.goal.SavingsGoal;
import com.spendwise.goal.SavingsGoalRepository;
import com.spendwise.notification.AlertService;
import com.spendwise.subscription.Subscription;
import com.spendwise.subscription.SubscriptionRepository;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionRepository;
import com.spendwise.user.User;
import com.spendwise.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Demo account with about four months of realistic data. Re-running resets this one account only. */
@Component
@RequiredArgsConstructor
public class DemoData {
    public static final String EMAIL = "demo@spendwise.app";
    public static final String PASSWORD = "Demo@1234";

    private record Kind(String title, int min, int max) {
    }

    private record Goal(String name, int target, int days, String description, int... contributions) {
    }

    private static final Map<String, List<Kind>> EXPENSES = Map.of(
            "Food", List.of(new Kind("Groceries", 600, 1800), new Kind("Swiggy order", 180, 650), new Kind("Cafe", 120, 380), new Kind("Canteen lunch", 80, 160)),
            "Transportation", List.of(new Kind("Metro recharge", 300, 500), new Kind("Auto ride", 60, 220), new Kind("Petrol", 500, 1200)),
            "Shopping", List.of(new Kind("Clothes", 700, 2800), new Kind("Amazon order", 300, 2200)),
            "Entertainment", List.of(new Kind("Movie tickets", 250, 700), new Kind("Gaming top-up", 150, 500)),
            "Education", List.of(new Kind("Books", 250, 900), new Kind("Online course", 500, 1500)),
            "Healthcare", List.of(new Kind("Pharmacy", 120, 650)),
            "Bills", List.of(new Kind("Mobile recharge", 299, 399), new Kind("Electricity bill", 600, 1400)),
            "Travel", List.of(new Kind("Weekend trip", 1500, 4500)));
    private static final List<String> MIX = List.of("Food", "Food", "Food", "Transportation", "Transportation", "Shopping", "Entertainment", "Education", "Healthcare", "Bills", "Travel");
    private static final List<String> METHODS = List.of("UPI", "UPI", "Debit Card", "Cash", "Credit Card");
    private static final Map<String, Integer> BUDGETS = Map.of("Food", 7000, "Transportation", 2500, "Shopping", 3500, "Entertainment", 1500, "Bills", 2000, "Education", 2000);

    private final UserRepository users;
    private final TransactionRepository transactions;
    private final BudgetRepository budgets;
    private final SubscriptionRepository subscriptions;
    private final SavingsGoalRepository goals;
    private final SavingsContributionRepository contributions;
    private final AlertService alerts;
    private final PasswordEncoder encoder;
    private final AppTime time;

    // Deterministic pseudo-random numbers, so every seed looks the same.
    private long seed;

    private double random() {
        seed = seed * 16807 % 2147483647;
        return (seed - 1) / 2147483646.0;
    }

    private <T> T pick(List<T> list) {
        return list.get((int) (random() * list.size()));
    }

    private int between(int a, int b) {
        return (int) Math.round(a + random() * (b - a));
    }

    @Transactional
    public int reset() {
        seed = 42;
        users.findByEmail(EMAIL).ifPresent(u -> {
            users.delete(u); // everything the account owns goes with it (ON DELETE CASCADE)
            users.flush();
        });
        User u = new User();
        u.setName("Demo Student");
        u.setEmail(EMAIL);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setOnboardingCompleted(true);
        u.setMonthlyIncome(BigDecimal.valueOf(35000));
        u.setTopSpendCategories(new ArrayList<>(List.of("Food", "Shopping")));
        u.setPrimaryGoal("buy");
        u.setMonthlySavingsTarget(BigDecimal.valueOf(12500));
        u.setInvestingInterest("maybe");
        u.setInteractionMode("both");
        Long id = users.saveAndFlush(u).getId();

        LocalDate today = time.today();
        List<Transaction> list = new ArrayList<>();
        for (int m = 3; m >= 0; m--) {
            LocalDate month = today.withDayOfMonth(1).minusMonths(m);
            int last = m == 0 ? today.getDayOfMonth() : month.lengthOfMonth();
            list.add(tx(id, "Monthly salary (internship)", 32000, "income", "Salary", month, 1, last, "Net Banking"));
            if (random() > 0.4) list.add(tx(id, "Freelance website project", between(4000, 9000), "income", "Freelance", month, between(8, 22), last, "UPI"));
            list.add(tx(id, "Hostel rent", 9000, "expense", "Rent", month, 3, last, "Net Banking"));
            int count = m == 0 ? Math.max(6, (int) Math.round(last * 0.9)) : 26;
            for (int i = 0; i < count; i++) {
                String category = pick(random() > 0.7 ? MIX : MIX.subList(0, MIX.size() - 1));
                Kind k = pick(EXPENSES.get(category));
                list.add(tx(id, k.title(), between(k.min(), k.max()), "expense", category, month, between(1, last), last, pick(METHODS)));
            }
        }
        transactions.saveAllAndFlush(list);

        for (LocalDate month : List.of(today, today.minusMonths(1))) {
            BUDGETS.forEach((category, limit) -> {
                Budget b = new Budget();
                b.setUserId(id);
                b.setCategory(category);
                b.setLimitAmount(BigDecimal.valueOf(limit));
                b.setBudgetMonth(month.getMonthValue());
                b.setBudgetYear(month.getYear());
                budgets.save(b);
            });
        }
        budgets.flush();
        BUDGETS.keySet().forEach(c -> alerts.checkBudget(id, c, time.now()));

        subscription(id, "Netflix", 199, "monthly", "Entertainment", 2, -300);
        subscription(id, "Spotify Premium", 119, "monthly", "Entertainment", 9, -500);
        subscription(id, "Cloud storage", 1300, "yearly", "Bills", 64, -301);
        subscription(id, "Gym membership", 2400, "quarterly", "Healthcare", 21, -160);
        subscription(id, "Mobile plan", 299, "monthly", "Bills", 5, -700);
        subscriptions.flush();
        alerts.remindUser(id);

        for (Goal g : List.of(
                new Goal("New laptop", 75000, 240, "For final-year project work", 12000, 8000, 9000, 6000),
                new Goal("Emergency fund", 50000, 365, "3 months of essential expenses", 5000, 5000, 5000, 5000),
                new Goal("Goa trip", 15000, 90, "Trip with friends after exams", 3000, 2500))) {
            goal(id, g, today);
        }
        return list.size();
    }

    private Transaction tx(Long userId, String title, int amount, String type, String category, LocalDate month, int day, int last, String method) {
        Transaction t = new Transaction();
        t.setUserId(userId);
        t.setTitle(title);
        t.setAmount(BigDecimal.valueOf(amount));
        t.setType(type);
        t.setCategory(category);
        t.setOccurredAt(time.noon(month.withDayOfMonth(Math.min(day, last))));
        t.setPaymentMethod(method);
        return t;
    }

    private Instant inDays(int days) {
        return time.noon(time.today().plusDays(days));
    }

    private void subscription(Long userId, String name, int amount, String cycle, String category, int next, int started) {
        Subscription s = new Subscription();
        s.setUserId(userId);
        s.setName(name);
        s.setAmount(BigDecimal.valueOf(amount));
        s.setBillingCycle(cycle);
        s.setCategory(category);
        s.setNextPaymentDate(inDays(next));
        s.setStartDate(inDays(started));
        subscriptions.save(s);
    }

    private void goal(Long userId, Goal g, LocalDate today) {
        SavingsGoal goal = new SavingsGoal();
        goal.setUserId(userId);
        goal.setName(g.name());
        goal.setTargetAmount(BigDecimal.valueOf(g.target()));
        goal.setTargetDate(inDays(g.days()));
        goal.setDescription(g.description());
        goals.saveAndFlush(goal);
        int total = 0;
        for (int i = 0; i < g.contributions().length; i++) {
            LocalDate date = today.withDayOfMonth(5).minusMonths(g.contributions().length - 1L - i);
            SavingsContribution c = new SavingsContribution();
            c.setUserId(userId);
            c.setGoalId(goal.getId());
            c.setAmount(BigDecimal.valueOf(g.contributions()[i]));
            c.setContributionDate(time.noon(date.isAfter(today) ? today : date));
            c.setNote(i == 0 ? "Starting amount" : "");
            contributions.save(c);
            total += g.contributions()[i];
        }
        goal.setCurrentAmount(BigDecimal.valueOf(total));
        alerts.checkMilestones(goal);
        goals.saveAndFlush(goal);
    }
}
