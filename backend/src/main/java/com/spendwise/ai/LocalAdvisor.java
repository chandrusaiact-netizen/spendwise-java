package com.spendwise.ai;

import com.spendwise.ai.FinancialContext.BudgetLine;
import com.spendwise.ai.FinancialContext.Expense;
import com.spendwise.ai.FinancialContext.GoalLine;
import com.spendwise.ai.FinancialContext.Month;
import com.spendwise.ai.FinancialContext.Period;
import com.spendwise.ai.FinancialContext.Share;
import com.spendwise.common.AppTime;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.Totals;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.spendwise.common.Money.format;
import static com.spendwise.common.Money.num;
import static com.spendwise.common.Money.round2;

/**
 * Insights and rule-based answers built only from the calculated figures. Used when no OpenAI key is
 * set, or when the provider fails, so the assistant never invents numbers.
 */
@Component
@RequiredArgsConstructor
public class LocalAdvisor {
    private static final Pattern AMOUNT = Pattern.compile("(?:₹|rs\\.?|inr)?\\s*(\\d{1,12}(?:\\.\\d{1,4})?)\\s*(k|thousand|lakh|lac)?", Pattern.CASE_INSENSITIVE);
    private final AppTime time;

    public record Insight(String kind, String category, String title, String message) {
        Insight(String kind, String title, String message) {
            this(kind, null, title, message);
        }
    }

    private String nice(String isoDate) {
        return isoDate == null ? "" : time.nice(LocalDate.parse(isoDate));
    }

    private static Map<String, Double> byCategory(List<Share> shares) {
        return shares.stream().collect(Collectors.toMap(Share::category, Share::total));
    }

    /** Rent is paid once a month, so only the remaining spending is projected forward. */
    private static double projectedExpense(FinancialContext ctx, double elapsed) {
        double rent = byCategory(ctx.expenseByCategoryThisMonth()).getOrDefault("Rent", 0.0);
        return round2(rent + (ctx.thisMonth().totalExpense() - rent) / elapsed);
    }

    public List<Insight> insights(FinancialContext ctx) {
        List<Insight> out = new ArrayList<>();
        Month tm = ctx.thisMonth();
        Totals lm = ctx.lastMonth();

        if (tm.totalIncome() > 0) {
            out.add(new Insight(tm.savingsRate() >= 20 ? "positive" : tm.savingsRate() >= 0 ? "neutral" : "negative", "Savings rate this month",
                    "You have saved " + num(tm.savingsRate()) + "% of your income this month (" + format(tm.netSavings()) + " of " + format(tm.totalIncome()) + ")."
                            + (tm.savingsRate() < 20 ? " A common target is 20% or more." : "")));
        }

        Map<String, Double> previous = byCategory(ctx.expenseByCategoryLastMonth());
        ctx.expenseByCategoryThisMonth().stream().limit(5).forEach(c -> {
            double before = previous.getOrDefault(c.category(), 0.0);
            if (before > 0 && c.total() > before) {
                out.add(new Insight("negative", c.category() + " spending is up", "You have already spent " + format(c.total()) + " on " + c.category()
                        + " this month, more than all of last month (" + format(before) + "), with " + (tm.daysInMonth() - tm.dayOfMonth()) + " days to go."));
            }
        });

        for (BudgetLine b : ctx.budgetsThisMonth()) {
            long pct = Math.round(b.percentage());
            if (b.percentage() >= 100) {
                out.add(new Insight("negative", b.category() + " budget exceeded", "Spent " + format(b.spent()) + " against a " + format(b.limit()) + " limit (" + pct + "%)."));
            } else if (b.percentage() >= 75) {
                out.add(new Insight("warning", b.category() + " budget at " + pct + "%", format(b.remaining()) + " left for the rest of the month."));
            } else if (tm.elapsed() > 0.5 && b.percentage() < 50) {
                out.add(new Insight("positive", b.category() + " budget on track", "Only " + pct + "% used with the month " + Math.round(tm.elapsed() * 100) + "% through."));
            }
        }

        double subs = ctx.subscriptions().monthlyTotal();
        if (subs > 0) {
            String share = ctx.avgMonthlyIncomeLast3Months() > 0 ? " (" + num(round2(subs / ctx.avgMonthlyIncomeLast3Months() * 100)) + "% of your average monthly income)" : "";
            out.add(new Insight("neutral", "Recurring subscriptions", ctx.subscriptions().activeCount() + " active subscription(s) cost about " + format(subs) + " a month" + share + "."));
        }

        if (lm.totalExpense() > 0 && tm.totalExpense() > 0 && tm.dayOfMonth() >= 5) {
            double projected = projectedExpense(ctx, tm.elapsed());
            Double change = FinanceService.percentChange(projected, lm.totalExpense());
            if (change != null && Math.abs(change) >= 10) {
                boolean up = change > 0;
                out.add(new Insight(up ? "warning" : "positive", up ? "Spending pace is higher" : "Spending pace is lower",
                        "At your current pace you would spend about " + format(projected) + " this month (estimate), " + num(Math.abs(change)) + "% " + (up ? "more" : "less")
                                + " than last month's actual " + format(lm.totalExpense()) + "."));
            }
        }

        if (!ctx.expenseByCategoryThisMonth().isEmpty()) {
            Share top = ctx.expenseByCategoryThisMonth().getFirst();
            out.add(new Insight("neutral", "spending", top.category() + " is your biggest expense", format(top.total()) + " this month, " + num(top.percentage()) + "% of everything you spent."));
        }
        double lastWeek = ctx.lastWeek().totalExpense();
        if (lastWeek > 0) {
            double week = ctx.thisWeek().totalExpense();
            out.add(new Insight(week <= lastWeek ? "positive" : "warning", "weekly", week <= lastWeek ? "Spending less than last week" : "This week is running higher",
                    format(week) + " spent so far this week, compared with " + format(lastWeek) + " for all of last week."));
        }
        ctx.savingsGoals().stream().filter(g -> g.progress() < 100).max(Comparator.comparingDouble(GoalLine::progress)).ifPresent(g ->
                out.add(new Insight("positive", "goals", "\"" + g.name() + "\" is " + Math.round(g.progress()) + "% funded",
                        g.dailyNeeded() != null ? "About " + format(g.dailyNeeded()) + " a day gets you there by " + nice(g.targetDate()) + "."
                                : format(g.remaining()) + " to go. Small regular contributions add up.")));

        if (out.isEmpty()) out.add(new Insight("neutral", "Not enough data yet", "Add a few income and expense transactions to see personalised insights."));
        return out;
    }

    /** Understands 5000, ₹5,000, 5k and 2 lakh. */
    public static Double parseAmount(String text) {
        Matcher m = AMOUNT.matcher(text.replace(",", ""));
        if (!m.find()) return null;
        double n = Double.parseDouble(m.group(1));
        String unit = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
        if (unit.equals("k") || unit.equals("thousand")) n *= 1000;
        if (unit.equals("lakh") || unit.equals("lac")) n *= 100000;
        return n > 0 ? n : null;
    }

    private static boolean asks(String q, String regex) {
        return Pattern.compile(regex).matcher(q).find();
    }

    private static String numbered(List<String> lines) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) s.append(i == 0 ? "" : "\n").append(i + 1).append(". ").append(lines.get(i));
        return s.toString();
    }

    public String answer(String message, FinancialContext ctx) {
        String q = message.toLowerCase(Locale.ROOT);
        Month tm = ctx.thisMonth();
        List<Share> categories = ctx.expenseByCategoryThisMonth();

        boolean recent = ctx.last30Days().transactionCount() > 0 && asks(q, "30|last month|week|biggest|largest|most expensive");
        if (tm.transactionCount() == 0 && !recent && ctx.latestRecordedPeriod() != null
                && asks(q, "spend|spent|expense|categor|summary|overview|save|saving|reduce|cut|lower|income|earn|advice|insight|statement") && !asks(q, "goal|afford|buy|budget")) {
            return latestPeriod(ctx.latestRecordedPeriod());
        }

        if (asks(q, "biggest|largest|highest expense|top expenses|most expensive") && !q.contains("categor")) {
            List<Expense> list = ctx.largestExpensesLast30Days();
            if (list.isEmpty()) return "You have no expenses in the last 30 days.";
            return "**Your biggest expenses in the last 30 days (actual):**\n"
                    + numbered(list.stream().map(t -> t.title() + " — " + format(t.amount()) + " (" + t.category() + ", " + t.date() + ")").toList());
        }

        if (asks(q, "every day|per day|daily|each day") && asks(q, "goal|reach|target|save")) {
            List<GoalLine> open = ctx.savingsGoals().stream().filter(g -> g.remaining() > 0).toList();
            if (open.isEmpty()) {
                return ctx.savingsGoals().isEmpty() ? "You have no savings goals yet. Create one on the Goals page and I can work out a daily amount."
                        : "All your savings goals are complete. Time to set a new one!";
            }
            return "Here's what each goal needs:\n" + open.stream().map(g -> g.dailyNeeded() != null
                    ? "- **" + g.name() + "**: " + format(g.remaining()) + " to go by " + nice(g.targetDate()) + " → about **" + format(g.dailyNeeded()) + " a day** (" + g.daysLeft() + " days left)"
                    : "- **" + g.name() + "**: " + format(g.remaining()) + " to go, no target date. At " + format(100) + " a day you'd get there in about " + (long) Math.ceil(g.remaining() / 100) + " days (estimate)."
            ).collect(Collectors.joining("\n"));
        }

        if (q.contains("week") && asks(q, "spend|spent|expense")) {
            String mostly = ctx.thisWeek().byCategory().stream().limit(2).map(Share::category).collect(Collectors.joining(" and "));
            // A part-week against a full week as a percentage would mislead, so give both amounts.
            return "**Actual:** you spent **" + format(ctx.thisWeek().totalExpense()) + "** this week so far" + (mostly.isEmpty() ? "" : ", mostly on " + mostly)
                    + ". All of last week you spent " + format(ctx.lastWeek().totalExpense()) + ".";
        }

        if (asks(q, "(how much|what).*(can i|could i) save")) return savingsForecast(ctx);
        if (asks(q, "afford|buy|purchase")) return affordability(q, ctx);

        if (asks(q, "highest|most|top|biggest") && asks(q, "categor|spend|expense")) {
            if (categories.isEmpty()) return "You have no expenses recorded this month yet.";
            return "**Actual:** your highest expense category this month is **" + categories.getFirst().category() + "** at " + format(categories.getFirst().total()) + ".\n\nTop categories:\n"
                    + numbered(categories.stream().limit(3).map(c -> c.category() + ": " + format(c.total()) + " (" + num(c.percentage()) + "%)").toList());
        }

        if (asks(q, "too much|overspend|reduce|cut|save more|lower")) return savingTips(ctx);

        if (asks(q, "last 30|past 30|summary|overview|30 days")) {
            Totals l = ctx.last30Days();
            String top = ctx.expenseByCategoryLast30Days().stream().limit(3).map(c -> c.category() + " (" + format(c.total()) + ")").collect(Collectors.joining(", "));
            return "**Last 30 days (actual):**\n- Income: " + format(l.totalIncome()) + "\n- Expenses: " + format(l.totalExpense()) + "\n- Net savings: " + format(l.netSavings())
                    + " (savings rate " + num(l.savingsRate()) + "%)\n- Transactions: " + l.transactionCount() + (top.isEmpty() ? "" : "\n- Top spending: " + top)
                    + "\n- Current balance: " + format(ctx.currentBalance());
        }

        if (asks(q, "save|saving")) {
            return "**Actual:** this month you earned " + format(tm.totalIncome()) + " and spent " + format(tm.totalExpense()) + ", so you saved **" + format(tm.netSavings())
                    + "** (savings rate " + num(tm.savingsRate()) + "%). Last month you saved " + format(ctx.lastMonth().netSavings()) + ".";
        }

        if (q.contains("budget")) {
            if (ctx.budgetsThisMonth().isEmpty()) return "You have no budgets set for this month. Create one on the Budgets page.";
            return "**Budgets this month (actual):**\n" + ctx.budgetsThisMonth().stream()
                    .map(b -> "- " + b.category() + ": " + format(b.spent()) + " of " + format(b.limit()) + " (" + Math.round(b.percentage()) + "%)").collect(Collectors.joining("\n"));
        }

        if (asks(q, "compare|last month|vs|versus")) {
            Double change = FinanceService.percentChange(tm.totalExpense(), ctx.lastMonth().totalExpense());
            return "**Actual:** this month (so far) you spent " + format(tm.totalExpense()) + "; last month you spent " + format(ctx.lastMonth().totalExpense())
                    + (change == null ? "" : " (" + (change > 0 ? "+" : "") + num(change) + "%)") + ". Note that this month is " + tm.dayOfMonth() + " of " + tm.daysInMonth() + " days in.";
        }

        if (asks(q, "spend|spent|expense")) {
            return "**Actual:** you have spent **" + format(tm.totalExpense()) + "** in " + tm.label() + " across " + categories.size() + " categories"
                    + (categories.isEmpty() ? "" : ", most on " + categories.getFirst().category() + " (" + format(categories.getFirst().total()) + ")") + ".";
        }

        if (asks(q, "income|earn")) return "**Actual:** your income in " + tm.label() + " is " + format(tm.totalIncome()) + ". Last month it was " + format(ctx.lastMonth().totalIncome()) + ".";
        if (q.contains("balance")) return "**Actual:** your current balance (all income minus all expenses) is " + format(ctx.currentBalance()) + ".";

        if (q.contains("goal")) {
            if (ctx.savingsGoals().isEmpty()) return "You have no savings goals yet.";
            return ctx.savingsGoals().stream().map(g -> "- " + g.name() + ": " + format(g.saved()) + " of " + format(g.target()) + " (" + num(g.progress()) + "%)").collect(Collectors.joining("\n"));
        }

        return "I can answer questions about your spending, income, savings, budgets, goals and affordability. Try \"How much did I spend this month?\" or \"Where am I spending too much?\"."
                + "\n\nQuick snapshot (actual): this month " + format(tm.totalIncome()) + " in, " + format(tm.totalExpense()) + " out.";
    }

    /** Nothing is recorded this month, so answer from the latest statement instead of saying zero. */
    private String latestPeriod(Period p) {
        String top = p.expenseByCategory().stream().limit(3).map(c -> c.category() + " (" + format(c.total()) + ")").collect(Collectors.joining(", "));
        return "Nothing is recorded this month yet, so this covers **" + nice(p.from()) + " to " + nice(p.to()) + "** (actual):\n- Income: " + format(p.totals().totalIncome())
                + "\n- Expenses: " + format(p.totals().totalExpense()) + "\n- Net savings: " + format(p.totals().netSavings()) + (top.isEmpty() ? "" : "\n- Top spending: " + top)
                + (p.advice().isEmpty() ? "" : "\n\n**What to do:**\n" + p.advice().stream().limit(3).map(a -> "- " + a).collect(Collectors.joining("\n")));
    }

    private static String savingsForecast(FinancialContext ctx) {
        Month tm = ctx.thisMonth();
        double expense = projectedExpense(ctx, Math.max(tm.elapsed(), 0.1));
        double income = tm.totalIncome() > 0 ? tm.totalIncome() : ctx.avgMonthlyIncomeLast3Months();
        double saved = round2(income - expense);
        String text = "**Actual so far:** " + format(tm.totalIncome()) + " income, " + format(tm.totalExpense()) + " spent (day " + tm.dayOfMonth() + " of " + tm.daysInMonth() + ").\n\n"
                + "**Estimate:** at your current pace you'd spend about " + format(expense) + " this month and save about **" + format(Math.max(0, saved)) + "**.";
        Double target = ctx.monthlySavingsTarget();
        if (target == null || target == 0) return text;
        if (saved >= target) return text + "\n\nThat beats your target of " + format(target) + ". 🎉";
        double gap = target - saved;
        return text + "\n\nYour target is " + format(target) + ", so you'd need to cut about " + format(gap) + " (≈" + format(gap / Math.max(1, tm.daysInMonth() - tm.dayOfMonth() + 1))
                + " a day for the rest of the month).";
    }

    private static String affordability(String q, FinancialContext ctx) {
        Double amount = parseAmount(q);
        if (amount == null) return "Tell me the amount, for example \"Can I afford a purchase of ₹5,000?\"";
        Month tm = ctx.thisMonth();
        double left = tm.netSavings();
        String assessment;
        if (amount > ctx.currentBalance()) {
            assessment = format(amount) + " is more than your recorded balance, so this purchase does not look affordable right now.";
        } else if (amount > left) {
            assessment = "you could cover " + format(amount) + " from your balance, but it is more than this month's net savings, so it would reduce your reserves by " + format(amount - Math.max(0, left)) + ".";
        } else {
            assessment = format(amount) + " fits within this month's net savings, leaving " + format(left - amount) + ". It looks affordable.";
        }
        return "**Actual:** your current balance is " + format(ctx.currentBalance()) + ", and this month you have " + format(tm.totalIncome()) + " income vs " + format(tm.totalExpense())
                + " expenses (net " + format(left) + ").\n\n**Assessment:** " + assessment
                + "\n\nConsider whether it is a need or a want, and keep an emergency fund of 3-6 months of expenses.";
    }

    private static String savingTips(FinancialContext ctx) {
        List<String> tips = new ArrayList<>();
        Map<String, Double> previous = byCategory(ctx.expenseByCategoryLastMonth());
        ctx.expenseByCategoryThisMonth().stream().limit(3).forEach(c -> {
            Double before = previous.get(c.category());
            tips.add("- **" + c.category() + "** — " + format(c.total()) + " this month" + (before == null ? "" : " (last month " + format(before) + ")")
                    + ". Setting a budget about 10% lower would save roughly " + format(c.total() * 0.1) + " a month (estimate).");
        });
        ctx.budgetsThisMonth().stream().filter(b -> b.percentage() >= 90)
                .forEach(b -> tips.add("- **" + b.category() + "** budget is at " + Math.round(b.percentage()) + "% — pause non-essential spending here."));
        if (ctx.subscriptions().monthlyTotal() > 0) {
            tips.add("- Review your " + ctx.subscriptions().activeCount() + " subscription(s) (" + format(ctx.subscriptions().monthlyTotal()) + "/month). Cancelling one unused service is an easy win.");
        }
        return tips.isEmpty() ? "I need some expense data to suggest savings. Add transactions and try again."
                : "Based on your actual spending, here is where you can cut back:\n\n" + String.join("\n", tips);
    }
}
