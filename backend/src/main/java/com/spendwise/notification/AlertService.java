package com.spendwise.notification;

import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.config.AppProperties;
import com.spendwise.goal.SavingsGoal;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.BudgetStatus;
import com.spendwise.subscription.Subscription;
import com.spendwise.subscription.SubscriptionRepository;
import com.spendwise.user.User;
import com.spendwise.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Creates budget, subscription, goal and monthly-summary alerts. Each alert is sent once only. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final SubscriptionRepository subscriptions;
    private final FinanceService finance;
    private final AppTime time;
    private final AppProperties props;
    private final Map<Long, Instant> lastRefresh = new ConcurrentHashMap<>();

    private record Threshold(int pct, String type, String title, String verb) {
    }

    private static final List<Threshold> THRESHOLDS = List.of(
            new Threshold(100, "budget_exceeded", "%s budget exceeded", "exceeded"),
            new Threshold(90, "budget_warning", "%s budget at 90%%", "used 90% of"),
            new Threshold(75, "budget_warning", "%s budget at 75%%", "used 75% of"));
    private static final List<Integer> MILESTONES = List.of(25, 50, 75, 100);

    private static boolean wants(User u, String type) {
        return switch (type) {
            case "budget_warning", "budget_exceeded" -> u.isNotifyBudgets();
            case "subscription_due" -> u.isNotifySubscriptions();
            case "goal_milestone" -> u.isNotifyGoals();
            default -> true;
        };
    }

    private boolean notify(Long userId, String type, String title, String message, String link, String dedupeKey) {
        User u = users.findById(userId).orElse(null);
        if (u == null || !wants(u, type)) return false;
        return notifications.insertOnce(userId, cut(title, 120), cut(message, 500), type, link, dedupeKey, Instant.now()) > 0;
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    /** After an expense changes: did that month's category budget pass 75, 90 or 100%? */
    @Transactional
    public void checkBudget(Long userId, String category, Instant date) {
        LocalDate d = time.dateOf(date);
        BudgetStatus s = finance.budgetStatus(userId, d.getMonthValue(), d.getYear()).stream().filter(b -> b.category().equalsIgnoreCase(category)).findFirst().orElse(null);
        if (s == null) return;
        THRESHOLDS.stream().filter(t -> s.percentage() >= t.pct()).findFirst().ifPresent(t -> notify(userId, t.type(), t.title().formatted(category),
                "You have " + t.verb() + " your " + category + " budget for " + time.monthYear(d) + ": " + Money.format(s.spent()) + " spent of " + Money.format(s.limit())
                        + " (" + Math.round(s.percentage()) + "%).",
                "/budgets", "budget:" + s.id() + ":" + t.pct() + ":" + Math.round(s.limit())));
    }

    /** Marks newly reached milestones on the goal; the caller saves it. */
    @Transactional
    public void checkMilestones(SavingsGoal g) {
        List<Integer> reached = MILESTONES.stream().filter(m -> g.percent() >= m && !g.milestones().contains(m)).toList();
        if (reached.isEmpty()) return;
        int top = Collections.max(reached);
        g.addMilestones(reached);
        boolean done = top == 100;
        notify(g.getUserId(), "goal_milestone", done ? "Goal reached: " + g.getName() : g.getName() + ": " + top + "% saved",
                done ? "Congratulations! You saved " + Money.format(g.getCurrentAmount()) + " and reached your \"" + g.getName() + "\" goal."
                        : "You have saved " + Money.format(g.getCurrentAmount()) + " of " + Money.format(g.getTargetAmount()) + " for \"" + g.getName() + "\".",
                "/goals", "goal:" + g.getId() + ":" + top);
    }

    private int remind(List<Subscription> due) {
        Instant today = time.startOf(time.today());
        int created = 0;
        for (Subscription s : due) {
            int days = time.daysBetween(today, s.getNextPaymentDate());
            String when = days < 0 ? "was due " + -days + " day(s) ago" : days == 0 ? "is due today" : "is due in " + days + " day(s)";
            if (notify(s.getUserId(), "subscription_due", s.getName() + " payment " + (days < 0 ? "overdue" : "coming up"),
                    "Your " + s.getName() + " payment of " + Money.format(s.getAmount()) + " " + when + " (" + time.longDate(s.getNextPaymentDate()) + ").",
                    "/subscriptions", "sub:" + s.getId() + ":" + time.dateOf(s.getNextPaymentDate()) + ":" + (days < 0 ? "overdue" : "soon"))) created++;
        }
        return created;
    }

    private Instant reminderHorizon() {
        return time.startOf(time.today().plusDays(4));
    }

    @Transactional
    public void remindUser(Long userId) {
        remind(subscriptions.findByUserIdAndStatusAndNextPaymentDateBefore(userId, "active", reminderHorizon()));
    }

    /** Opening the bell also refreshes reminders, at most once every five minutes per user. */
    @Transactional
    public void refresh(Long userId) {
        Instant now = Instant.now();
        Instant last = lastRefresh.get(userId);
        if (last != null && Duration.between(last, now).toMinutes() < 5) return;
        lastRefresh.put(userId, now);
        remindUser(userId);
    }

    /** Every morning, and once shortly after startup in case the server was off at 8:00. */
    @Scheduled(cron = "0 0 8 * * *", zone = "${app.timezone}")
    @Scheduled(initialDelay = 5000, fixedDelay = Long.MAX_VALUE)
    @Transactional
    public void dailyReminders() {
        if (!props.jobsEnabled()) return;
        int n = remind(subscriptions.findByStatusAndNextPaymentDateBefore("active", reminderHorizon()));
        if (n > 0) log.info("Created {} subscription reminder(s)", n);
    }

    @Scheduled(cron = "0 30 8 1 * *", zone = "${app.timezone}")
    @Transactional
    public void monthlySummaries() {
        if (!props.jobsEnabled()) return;
        DateRange r = time.lastMonth();
        LocalDate month = time.dateOf(r.start());
        for (Long id : users.findAllIds()) {
            FinanceService.Totals t = finance.totals(id, r);
            if (t.transactionCount() == 0) continue;
            notify(id, "summary", "Your " + time.monthYear(month) + " summary",
                    "Income " + Money.format(t.totalIncome()) + ", expenses " + Money.format(t.totalExpense()) + ", net savings " + Money.format(t.netSavings())
                            + " (" + Money.num(t.savingsRate()) + "% savings rate).",
                    "/reports", "summary:" + month.getYear() + "-" + month.getMonthValue());
        }
    }
}
