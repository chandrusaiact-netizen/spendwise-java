package com.spendwise.user;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** What the client may see about a user. The password hash is never part of it. */
public record UserDto(
        @JsonProperty("_id") String id,
        String name,
        String email,
        String currency,
        Preferences preferences,
        boolean onboardingCompleted,
        FinancialProfile financialProfile,
        Instant createdAt,
        Instant updatedAt) {

    public record Preferences(String theme, boolean emailReminders, boolean notifyBudgets, boolean notifySubscriptions,
                              boolean notifyGoals, boolean voiceReplies, double voiceRate) {
    }

    public record FinancialProfile(BigDecimal monthlyIncome, List<String> topSpendCategories, String primaryGoal,
                                   BigDecimal monthlySavingsTarget, String investingInterest, String interactionMode) {
    }

    public static UserDto of(User u) {
        return new UserDto(String.valueOf(u.getId()), u.getName(), u.getEmail(), u.getCurrency(),
                new Preferences(u.getTheme(), u.isEmailReminders(), u.isNotifyBudgets(), u.isNotifySubscriptions(),
                        u.isNotifyGoals(), u.isVoiceReplies(), u.getVoiceRate()),
                u.isOnboardingCompleted(),
                new FinancialProfile(u.getMonthlyIncome(), List.copyOf(u.getTopSpendCategories()), u.getPrimaryGoal(),
                        u.getMonthlySavingsTarget(), u.getInvestingInterest(), u.getInteractionMode()),
                u.getCreatedAt(), u.getUpdatedAt());
    }
}
