package com.spendwise.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.spendwise.common.Validation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AuthRequests {
    private AuthRequests() {
    }

    private static String cleanEmail(String s) {
        return s == null ? null : s.trim().toLowerCase(Locale.ROOT);
    }

    // BCrypt only reads the first 72 bytes, so longer passwords are refused instead of silently cut.
    public record Register(
            @NotNull(message = "Name is required") @Size(min = 2, max = 80, message = "Name must be at least 2 characters") String name,
            @NotBlank(message = "Email is required") @Email(regexp = EMAIL, message = "Enter a valid email address") @Size(max = 254) String email,
            @NotNull(message = "Password is required") @Size(min = 8, message = "Password must be at least 8 characters")
            @Size(max = 72, message = "Password is too long")
            @Pattern(regexp = "(?s).*[A-Za-z].*", message = "Password must contain a letter")
            @Pattern(regexp = "(?s).*\\d.*", message = "Password must contain a number") String password,
            @NotNull(message = "Confirm your password") String confirmPassword) {
        public Register {
            name = Validation.trim(name);
            email = cleanEmail(email);
        }
    }

    public record Login(
            @NotBlank(message = "Email is required") @Email(regexp = EMAIL, message = "Enter a valid email address") String email,
            @NotBlank(message = "Password is required") @Size(max = 128) String password) {
        public Login {
            email = cleanEmail(email);
        }
    }

    public record ChangePassword(
            @NotBlank(message = "Current password is required") @Size(max = 128) String currentPassword,
            @NotNull(message = "New password is required") @Size(min = 8, message = "Password must be at least 8 characters")
            @Size(max = 72, message = "Password is too long")
            @Pattern(regexp = "(?s).*[A-Za-z].*", message = "Password must contain a letter")
            @Pattern(regexp = "(?s).*\\d.*", message = "Password must contain a number") String newPassword,
            @NotNull(message = "Confirm your password") String confirmPassword) {
    }

    private static final String EMAIL = "[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}";

    public record Profile(
            @Size(min = 2, max = 80) String name,
            @Email(regexp = EMAIL, message = "Enter a valid email address") @Size(max = 254) String email,
            @Pattern(regexp = "INR|USD|EUR|GBP", message = "Unsupported currency") String currency,
            @Valid Preferences preferences,
            @Valid FinancialProfile financialProfile) {
        public Profile {
            name = Validation.trim(name);
            email = cleanEmail(email);
        }
    }

    public record Preferences(
            @Pattern(regexp = "light|dark|system") String theme,
            Boolean emailReminders, Boolean notifyBudgets, Boolean notifySubscriptions, Boolean notifyGoals, Boolean voiceReplies,
            @DecimalMin("0.5") @DecimalMax("2") Double voiceRate) {
    }

    /** Remembers which fields were sent, so "not sent" (keep) differs from "sent as null" (clear). */
    @Getter
    public static class FinancialProfile {
        @DecimalMin("0") @DecimalMax("100000000")
        private BigDecimal monthlyIncome;
        @Size(max = 8)
        private List<@NotNull @Size(max = 40) String> topSpendCategories;
        @Pattern(regexp = "save|buy|emergency|invest|manage")
        private String primaryGoal;
        @DecimalMin("0") @DecimalMax("100000000")
        private BigDecimal monthlySavingsTarget;
        @Pattern(regexp = "yes|maybe|no")
        private String investingInterest;
        @Pattern(regexp = "typing|voice|both")
        private String interactionMode;
        @JsonIgnore
        private final Set<String> sent = new HashSet<>();

        public void setMonthlyIncome(BigDecimal v) { monthlyIncome = v; sent.add("monthlyIncome"); }
        public void setTopSpendCategories(List<String> v) { topSpendCategories = v; sent.add("topSpendCategories"); }
        public void setPrimaryGoal(String v) { primaryGoal = v; sent.add("primaryGoal"); }
        public void setMonthlySavingsTarget(BigDecimal v) { monthlySavingsTarget = v; sent.add("monthlySavingsTarget"); }
        public void setInvestingInterest(String v) { investingInterest = v; sent.add("investingInterest"); }
        public void setInteractionMode(String v) { interactionMode = v; sent.add("interactionMode"); }
    }
}
