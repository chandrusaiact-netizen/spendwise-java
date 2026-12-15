package com.spendwise.user;

import com.spendwise.common.Audited;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "users")
public class User extends Audited {
    private String name;
    private String email;
    private String passwordHash;
    private String currency = "INR";

    private String theme = "system";
    private boolean emailReminders = false;
    private boolean notifyBudgets = true;
    private boolean notifySubscriptions = true;
    private boolean notifyGoals = true;
    private boolean voiceReplies = true;
    private double voiceRate = 1;

    // Answers from first-time onboarding; editable later in Profile.
    private boolean onboardingCompleted = false;
    private BigDecimal monthlyIncome;
    private String primaryGoal;
    private BigDecimal monthlySavingsTarget;
    private String investingInterest;
    private String interactionMode;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_spend_categories", joinColumns = @JoinColumn(name = "user_id"))
    @OrderColumn(name = "position")
    @Column(name = "category")
    private List<String> topSpendCategories = new ArrayList<>();
}
