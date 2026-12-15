package com.spendwise.ai;

import com.spendwise.ai.FinancialContext.BudgetLine;
import com.spendwise.ai.FinancialContext.Expense;
import com.spendwise.ai.FinancialContext.GoalLine;
import com.spendwise.ai.FinancialContext.Month;
import com.spendwise.ai.FinancialContext.Period;
import com.spendwise.ai.FinancialContext.Share;
import com.spendwise.ai.FinancialContext.Subscriptions;
import com.spendwise.ai.FinancialContext.Week;
import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.goal.SavingsGoal;
import com.spendwise.goal.SavingsGoalRepository;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.Totals;
import com.spendwise.transaction.TransactionRepository;
import com.spendwise.user.User;
import com.spendwise.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static com.spendwise.common.Money.round2;

@Component
@RequiredArgsConstructor
public class FinancialContextBuilder {
    private final FinanceService finance;
    private final TransactionRepository transactions;
    private final SavingsGoalRepository goals;
    private final UserRepository users;
    private final SpendingReview reviews;
    private final AppTime time;

    @Transactional(readOnly = true)
    public FinancialContext build(Long userId) {
        LocalDate today = time.today();
        DateRange month = time.thisMonth();
        DateRange week = time.week();
        DateRange last30 = time.last30();
        LocalDate first = today.withDayOfMonth(1);

        Totals tm = finance.totals(userId, month);
        Totals tw = finance.totals(userId, week);
        Totals three = finance.totals(userId, time.days(first.minusMonths(3), first, null));
        FinanceService.SubscriptionSummary subs = finance.subscriptionSummary(userId, 30);
        User user = users.findById(userId).orElseThrow();

        return new FinancialContext("INR", today.toString(), finance.balance(userId),
                new Month(time.monthYear(today), today.getDayOfMonth(), today.lengthOfMonth(), tm.totalIncome(), tm.totalExpense(), tm.netSavings(), tm.savingsRate(), tm.transactionCount()),
                finance.totals(userId, time.lastMonth()), finance.totals(userId, last30),
                round2(three.totalExpense() / 3), round2(three.totalIncome() / 3),
                shares(userId, month), shares(userId, time.lastMonth()), shares(userId, last30),
                finance.budgetStatus(userId, today.getMonthValue(), today.getYear()).stream()
                        .map(b -> new BudgetLine(b.category(), b.limit(), b.spent(), b.remaining(), b.percentage())).toList(),
                new Subscriptions(subs.activeCount(), subs.monthlyTotal()),
                new Week(tw.totalIncome(), tw.totalExpense(), tw.netSavings(), shares(userId, week)),
                finance.totals(userId, time.lastWeek()),
                user.getMonthlySavingsTarget() == null ? null : Money.d(user.getMonthlySavingsTarget()),
                goals.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(this::line).toList(),
                transactions.largestExpenses(userId, last30.start(), last30.end(), Limit.of(5)).stream()
                        .map(t -> new Expense(t.getTitle(), Money.d(t.getAmount()), t.getCategory(), time.dateOf(t.getOccurredAt()).toString())).toList(),
                latest(userId));
    }

    private Period latest(Long userId) {
        SpendingReview.Review r = reviews.review(userId, null, null);
        return r.from() == null ? null : new Period(r.from(), r.to(), r.totals(),
                r.categories().stream().map(c -> new Share(c.category(), c.total(), c.percentage())).toList(),
                r.advice().stream().map(a -> a.title() + ". " + a.message()).toList());
    }

    private List<Share> shares(Long userId, DateRange r) {
        return finance.categories(userId, r, "expense").stream().map(c -> new Share(c.category(), c.total(), c.percentage())).toList();
    }

    private GoalLine line(SavingsGoal g) {
        Integer days = g.getTargetDate() == null ? null : Math.max(1, time.daysBetween(time.now(), g.getTargetDate()));
        double left = g.remaining();
        return new GoalLine(g.getName(), Money.d(g.getTargetAmount()), Money.d(g.getCurrentAmount()), left, g.progress(),
                g.getTargetDate() == null ? null : time.dateOf(g.getTargetDate()).toString(), days, days != null && left > 0 ? round2(left / days) : null);
    }
}
