package com.spendwise.progress;

import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.goal.SavingsContributionRepository;
import com.spendwise.goal.SavingsGoal;
import com.spendwise.goal.SavingsGoalRepository;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.BudgetStatus;
import com.spendwise.report.FinanceService.Totals;
import com.spendwise.transaction.TransactionRepository;
import com.spendwise.user.User;
import com.spendwise.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.spendwise.common.Money.format;
import static com.spendwise.common.Money.round2;

/**
 * Savings progress, streaks, the weekly challenge, badges and motivation. All of it is worked out from
 * recorded transactions and contributions; there is no made-up score.
 */
@Service
@RequiredArgsConstructor
public class ProgressService {
    private final FinanceService finance;
    private final TransactionRepository transactions;
    private final SavingsContributionRepository contributions;
    private final SavingsGoalRepository goals;
    private final UserRepository users;
    private final AppTime time;

    public record Progress(MonthView month, WeekView week, double balance, double totalContributed, Today today, StreakView streak, Challenge challenge,
                           List<Badge> badges, long earnedBadges, Motivation motivation, boolean profileComplete) {
    }

    public record MonthView(String label, double income, double expenses, double savings, double savingsRate, Double target, Double targetProgress, Double remainingBudget, int daysLeft) {
    }

    public record WeekView(double income, double expenses, double net, double setAside, double lastWeekExpenses) {
    }

    public record Today(double spent, Double limit, Boolean within) {
    }

    public record Streak(int current, int best) {
    }

    public record StreakView(int current, int best, Double dailyLimit, String basis) {
    }

    public record Challenge(String title, String description, double limit, double spent, double progress, String status, int daysRemaining) {
    }

    public record Badge(String id, String title, String description, boolean earned, Integer progress) {
    }

    public record Motivation(String headline, List<String> all) {
    }

    /** Days in a row (ending today) within the daily limit. Days before the first transaction never count. */
    public static Streak streak(Map<LocalDate, Double> spent, Double limit, LocalDate firstDay, LocalDate today) {
        if (limit == null || limit == 0 || firstDay == null) return new Streak(0, 0);
        int current = 0;
        int best = 0;
        int run = 0;
        boolean unbroken = true;
        for (LocalDate d = today; !d.isBefore(firstDay); d = d.minusDays(1)) {
            if (spent.getOrDefault(d, 0.0) <= limit) {
                run++;
                if (unbroken) current = run;
            } else {
                unbroken = false;
                run = 0;
            }
            best = Math.max(best, run);
        }
        return new Streak(current, best);
    }

    private static int pct(double value, double of) {
        return (int) Math.min(100, Math.round(value / of * 100));
    }

    @Transactional(readOnly = true)
    public Progress get(Long userId) {
        User user = users.findById(userId).orElseThrow();
        LocalDate today = time.today();
        DateRange week = time.week();
        LocalDate historyStart = today.minusDays(89);

        Totals tm = finance.totals(userId, time.thisMonth());
        Totals wk = finance.totals(userId, week);
        Totals lw = finance.totals(userId, time.lastWeek());
        List<SavingsGoal> allGoals = goals.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        long count = transactions.countByUserId(userId);

        // Monthly savings target
        Double target = user.getMonthlySavingsTarget() == null || user.getMonthlySavingsTarget().signum() == 0 ? null : Money.d(user.getMonthlySavingsTarget());
        double income = tm.totalIncome() > 0 ? tm.totalIncome() : Money.d(user.getMonthlyIncome());
        double savings = tm.netSavings();
        Double targetProgress = target == null ? null : Math.clamp(round2(savings / target * 100), 0, 100);
        Double remaining = income > 0 ? round2(income - (target == null ? 0 : target) - tm.totalExpense()) : null;

        // Daily limit: with a target, what can be spent per day and still reach it; otherwise the 30-day average.
        boolean byTarget = target != null && income > 0;
        double perDay = byTarget ? round2(Math.max(0, income - target) / today.lengthOfMonth()) : round2(finance.totals(userId, time.last30()).totalExpense() / 30);
        Double limit = byTarget || perDay > 0 ? (Double) perDay : null;

        Map<LocalDate, Double> spent = new HashMap<>();
        transactions.entries(userId, time.startOf(historyStart), time.startOf(today.plusDays(1))).stream().filter(e -> "expense".equals(e.type()))
                .forEach(e -> spent.merge(time.dateOf(e.at()), Money.d(e.amount()), Double::sum));
        Instant firstAt = transactions.firstDate(userId);
        LocalDate first = firstAt == null ? null : time.dateOf(firstAt);
        Streak streak = streak(spent, limit, first == null || first.isAfter(historyStart) ? first : historyStart, today);
        double spentToday = round2(spent.getOrDefault(today, 0.0));

        double contributed = round2(Money.d(contributions.total(userId)));
        double setAside = round2(Money.d(contributions.total(userId, week.start(), week.end())));
        List<Badge> badges = badges(userId, today, count, contributed, streak, allGoals, target != null && savings >= target);
        List<String> messages = messages(tm, wk, lw, setAside, target, streak, allGoals, count, today);

        return new Progress(
                new MonthView(time.monthYear(today), tm.totalIncome(), tm.totalExpense(), savings, tm.savingsRate(), target, targetProgress, remaining, today.lengthOfMonth() - today.getDayOfMonth() + 1),
                new WeekView(wk.totalIncome(), wk.totalExpense(), wk.netSavings(), setAside, lw.totalExpense()),
                finance.balance(userId), contributed,
                new Today(spentToday, limit, limit == null ? null : (Boolean) (spentToday <= limit)),
                new StreakView(streak.current(), streak.best(), limit, byTarget ? "target" : "average"),
                challenge(wk, lw, time.daysBetween(time.now(), week.end()) - 1),
                badges, badges.stream().filter(Badge::earned).count(),
                // Changes daily instead of on every refresh.
                new Motivation(messages.get(today.getDayOfYear() % messages.size()), messages), target != null);
    }

    private static Challenge challenge(Totals wk, Totals lw, int daysRemaining) {
        if (lw.totalExpense() <= 0) return null;
        double limit = Math.max(100, Math.round(lw.totalExpense() * 0.9 / 100) * 100);
        String status = wk.totalExpense() > limit ? "missed" : daysRemaining <= 0 ? "completed" : "on_track";
        return new Challenge("Spend under " + format(limit) + " this week", "That's 10% less than last week (" + format(lw.totalExpense()) + ").",
                limit, wk.totalExpense(), round2(Math.min(100, wk.totalExpense() / limit * 100)), status, Math.max(0, daysRemaining));
    }

    private List<Badge> badges(Long userId, LocalDate today, long count, double contributed, Streak streak, List<SavingsGoal> goals, boolean targetHit) {
        LocalDate last = today.minusMonths(1);
        List<BudgetStatus> lastBudgets = finance.budgetStatus(userId, last.getMonthValue(), last.getYear());
        return List.of(
                new Badge("first_step", "First Step", "Recorded your first transaction", count > 0, null),
                new Badge("tracker", "Habit Builder", "Logged 30 transactions", count >= 30, pct(count, 30)),
                new Badge("first_1000", "First ₹1,000 Saved", "Put ₹1,000 towards your goals", contributed >= 1000, pct(contributed, 1000)),
                new Badge("streak_3", "3-Day Streak", "Stayed within your daily limit 3 days in a row", streak.best() >= 3, pct(streak.best(), 3)),
                new Badge("streak_7", "7 Days of Smart Spending", "A full week within your daily limit", streak.best() >= 7, pct(streak.best(), 7)),
                new Badge("halfway", "Halfway There", "Reached 50% of a savings goal", goals.stream().anyMatch(g -> g.percent() >= 50), null),
                new Badge("goal_done", "Goal Achieved", "Completed a savings goal", goals.stream().anyMatch(g -> g.percent() >= 100), null),
                new Badge("target_hit", "Target Hit", "Reached your monthly savings target", targetHit, null),
                new Badge("budget_keeper", "Budget Keeper", "Stayed within every budget last month", !lastBudgets.isEmpty() && lastBudgets.stream().allMatch(b -> b.spent() <= b.limit()), null));
    }

    private static List<String> messages(Totals tm, Totals wk, Totals lw, double setAside, Double target, Streak streak, List<SavingsGoal> goals, long count, LocalDate today) {
        List<String> out = new ArrayList<>();
        double savings = tm.netSavings();
        if (setAside > 0) out.add("You set aside " + format(setAside) + " for your goals this week. Keep going!");
        if (wk.netSavings() > 0) out.add("You're " + format(wk.netSavings()) + " ahead this week. Small wins add up.");
        if (target != null && savings > 0 && savings < target) out.add(format(target - savings) + " more and you hit this month's target.");
        if (target != null && savings >= target) out.add("Monthly target reached! Every extra rupee now is a bonus.");
        if (streak.current() >= 2) out.add(streak.current() + " days in a row within your daily limit. Nice discipline.");
        if (lw.totalExpense() > 0 && wk.totalExpense() < lw.totalExpense() && today.getDayOfWeek() != DayOfWeek.MONDAY) {
            out.add("You've spent " + format(wk.totalExpense()) + " so far this week, compared with " + format(lw.totalExpense()) + " all of last week.");
        }
        goals.stream().filter(g -> g.percent() >= 60 && g.percent() < 100).max(Comparator.comparingDouble(SavingsGoal::percent))
                .ifPresent(g -> out.add("You're " + Math.round(g.percent()) + "% of the way to \"" + g.getName() + "\". You're getting closer."));
        if (out.isEmpty()) out.add(count > 0 ? "Every small saving makes a difference." : "Add your first transaction to start your savings story.");
        return out;
    }
}
