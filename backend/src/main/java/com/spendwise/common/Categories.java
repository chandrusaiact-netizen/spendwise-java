package com.spendwise.common;

import java.util.List;
import java.util.Map;

public final class Categories {
    private Categories() {
    }

    public static final List<String> INCOME = List.of("Salary", "Freelance", "Business", "Investments", "Other Income");
    public static final List<String> EXPENSE = List.of("Food", "Transportation", "Shopping", "Education", "Entertainment",
            "Healthcare", "Rent", "Bills", "Travel", "Other Expenses");
    public static final List<String> PAYMENT_METHODS = List.of("Cash", "Debit Card", "Credit Card", "UPI", "Net Banking", "Wallet", "Other");

    /** Converts one billing cycle's amount into an average monthly amount. */
    public static final Map<String, Double> MONTHLY_FACTOR = Map.of("weekly", 52.0 / 12, "monthly", 1.0, "quarterly", 1.0 / 3, "yearly", 1.0 / 12);
}
