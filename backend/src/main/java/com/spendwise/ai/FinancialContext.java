package com.spendwise.ai;

import com.spendwise.report.FinanceService.Totals;

import java.util.List;

/**
 * A compact, anonymous snapshot of the user's finances: totals and a few recent large expenses.
 * This is the only financial data that can leave the server for the AI provider. It has no name, email or ids.
 */
public record FinancialContext(
        String currency,
        String today,
        double currentBalance,
        Month thisMonth,
        Totals lastMonth,
        Totals last30Days,
        double avgMonthlyExpenseLast3Months,
        double avgMonthlyIncomeLast3Months,
        List<Share> expenseByCategoryThisMonth,
        List<Share> expenseByCategoryLastMonth,
        List<Share> expenseByCategoryLast30Days,
        List<BudgetLine> budgetsThisMonth,
        Subscriptions subscriptions,
        Week thisWeek,
        Totals lastWeek,
        Double monthlySavingsTarget,
        List<GoalLine> savingsGoals,
        List<Expense> largestExpensesLast30Days,
        Period latestRecordedPeriod) {

    /** The latest 90 days with transactions. It may be older than this month, for example after importing an old statement. */
    public record Period(String from, String to, Totals totals, List<Share> expenseByCategory, List<String> advice) {
    }

    public record Month(String label, int dayOfMonth, int daysInMonth, double totalIncome, double totalExpense, double netSavings, double savingsRate, long transactionCount) {
        double elapsed() {
            return (double) dayOfMonth / daysInMonth;
        }
    }

    public record Week(double totalIncome, double totalExpense, double netSavings, List<Share> byCategory) {
    }

    public record Share(String category, double total, double percentage) {
    }

    public record BudgetLine(String category, double limit, double spent, double remaining, double percentage) {
    }

    public record Subscriptions(int activeCount, double monthlyTotal) {
    }

    public record GoalLine(String name, double target, double saved, double remaining, double progress, String targetDate, Integer daysLeft, Double dailyNeeded) {
    }

    public record Expense(String title, double amount, String category, String date) {
    }
}
