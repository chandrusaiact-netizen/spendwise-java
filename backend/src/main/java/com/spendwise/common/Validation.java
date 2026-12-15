package com.spendwise.common;

import jakarta.validation.groups.Default;

/** Shared validation groups and patterns. */
public final class Validation {
    private Validation() {
    }

    /** Required-field checks apply only when creating; updates may send just the changed fields. */
    public interface Create extends Default {
    }

    public static final String TYPE = "income|expense";
    public static final String CYCLE = "weekly|monthly|quarterly|yearly";
    public static final String METHOD = "Cash|Debit Card|Credit Card|UPI|Net Banking|Wallet|Other";

    public static String trim(String s) {
        return s == null ? null : s.trim();
    }
}
