package com.spendwise.goal;

import com.spendwise.common.Audited;
import com.spendwise.common.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Getter
@Setter
@Entity
@Table(name = "savings_goals")
public class SavingsGoal extends Audited {
    private Long userId;
    private String name;
    private BigDecimal targetAmount;
    private BigDecimal currentAmount = BigDecimal.ZERO;
    private Instant targetDate;
    private String description = "";
    /** Milestones already announced, e.g. "25,50". */
    private String milestonesNotified = "";

    public List<Integer> milestones() {
        return milestonesNotified.isEmpty() ? List.of() : Arrays.stream(milestonesNotified.split(",")).map(Integer::valueOf).toList();
    }

    public void addMilestones(Collection<Integer> more) {
        TreeSet<Integer> all = new TreeSet<>(milestones());
        all.addAll(more);
        milestonesNotified = all.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    /** Unrounded percentage saved; can go past 100. */
    public double percent() {
        double target = Money.d(targetAmount);
        return target > 0 ? Money.d(currentAmount) / target * 100 : 0;
    }

    public double progress() {
        return Math.min(100, Money.round2(percent()));
    }

    public double remaining() {
        return Money.round2(Math.max(0, Money.d(targetAmount) - Money.d(currentAmount)));
    }
}
