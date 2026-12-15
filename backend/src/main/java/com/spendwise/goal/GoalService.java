package com.spendwise.goal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.spendwise.common.ApiException;
import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.common.Validation;
import com.spendwise.common.Validation.Create;
import com.spendwise.notification.AlertService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GoalService {
    private static final double DAYS_PER_MONTH = 30.44;
    private final SavingsGoalRepository goals;
    private final SavingsContributionRepository contributions;
    private final AlertService alerts;
    private final AppTime time;

    @Getter
    public static class Save {
        @NotNull(groups = Create.class, message = "Name is required")
        @Size(min = 1, max = 80, message = "Name must be 1 to 80 characters")
        private String name;
        @NotNull(groups = Create.class, message = "Target amount is required")
        @DecimalMin(value = "1", message = "Target must be at least 1")
        @DecimalMax(value = "1000000000", message = "Amount is too large")
        private BigDecimal targetAmount;
        @DecimalMin(value = "0", message = "Amount can't be negative")
        @DecimalMax(value = "1000000000", message = "Amount is too large")
        private BigDecimal currentAmount;
        private Instant targetDate;
        @Size(max = 300, message = "Description is too long")
        private String description;
        /** True when the request included targetDate, even as null (which clears it). */
        @JsonIgnore
        private boolean targetDateSent;

        public void setName(String v) { name = Validation.trim(v); }
        public void setTargetAmount(BigDecimal v) { targetAmount = v; }
        public void setCurrentAmount(BigDecimal v) { currentAmount = v; }
        public void setTargetDate(Instant v) { targetDate = v; targetDateSent = true; }
        public void setDescription(String v) { description = Validation.trim(v); }
    }

    public record NewContribution(
            @NotNull(message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be greater than 0") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal amount,
            Instant contributionDate,
            @Size(max = 200, message = "Note is too long") String note) {
    }

    public record ContributionDto(@JsonProperty("_id") String id, String goalId, BigDecimal amount, Instant contributionDate, String note) {
        static ContributionDto of(SavingsContribution c) {
            return new ContributionDto(String.valueOf(c.getId()), String.valueOf(c.getGoalId()), c.getAmount(), c.getContributionDate(), c.getNote());
        }
    }

    public record GoalDto(@JsonProperty("_id") String id, String userId, String name, BigDecimal targetAmount, BigDecimal currentAmount, Instant targetDate,
                          String description, List<Integer> milestonesNotified, Instant createdAt, Instant updatedAt) {
        static GoalDto of(SavingsGoal g) {
            return new GoalDto(String.valueOf(g.getId()), String.valueOf(g.getUserId()), g.getName(), g.getTargetAmount(), g.getCurrentAmount(), g.getTargetDate(),
                    g.getDescription(), g.milestones(), g.getCreatedAt(), g.getUpdatedAt());
        }
    }

    /** A goal plus its progress and an estimate of when it will be reached. */
    public record GoalView(@JsonUnwrapped GoalDto goal, double progress, double remaining, Double monthlyAverage,
                           Double monthlyRequired, Instant projectedDate, String status, List<ContributionDto> contributions) {
    }

    public record Contributed(GoalDto goal, ContributionDto contribution) {
    }

    @Transactional(readOnly = true)
    public List<GoalView> list(Long userId) {
        Map<Long, List<SavingsContribution>> byGoal = contributions.findByUserIdOrderByContributionDateDescIdDesc(userId).stream()
                .collect(Collectors.groupingBy(SavingsContribution::getGoalId));
        return goals.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(g -> view(g, byGoal.getOrDefault(g.getId(), List.of()))).toList();
    }

    /** Projects completion from the average monthly contribution so far. */
    private GoalView view(SavingsGoal g, List<SavingsContribution> cs) {
        List<ContributionDto> recent = cs.stream().limit(10).map(ContributionDto::of).toList();
        GoalDto dto = GoalDto.of(g);
        double remaining = g.remaining();
        if (remaining == 0) return new GoalView(dto, g.progress(), 0, null, null, null, "completed", recent);

        Instant now = time.now();
        Double required = null;
        if (g.getTargetDate() != null) {
            double monthsLeft = Math.max(time.daysBetween(now, g.getTargetDate()) / DAYS_PER_MONTH, 0);
            required = Money.round2(monthsLeft > 0 ? remaining / monthsLeft : remaining);
        }
        if (cs.isEmpty()) return new GoalView(dto, g.progress(), remaining, null, required, null, "no_history", recent);

        Instant first = cs.stream().map(SavingsContribution::getContributionDate).min(Instant::compareTo).orElse(now);
        double months = Math.max(time.daysBetween(first, now) / DAYS_PER_MONTH, 1);
        double average = Money.round2(cs.stream().mapToDouble(c -> Money.d(c.getAmount())).sum() / months);
        Instant projected = null;
        if (average > 0) {
            double days = remaining / average * DAYS_PER_MONTH;
            if (days < 365 * 200) projected = now.plus(Duration.ofSeconds(Math.round(days * 86400)));
        }
        String status = "in_progress";
        if (g.getTargetDate() != null) status = projected != null && !projected.isAfter(g.getTargetDate()) ? "on_track" : "behind";
        return new GoalView(dto, g.progress(), remaining, average, required, projected, status, recent);
    }

    @Transactional
    public GoalDto create(Long userId, Save r) {
        SavingsGoal g = new SavingsGoal();
        g.setUserId(userId);
        apply(g, r);
        goals.saveAndFlush(g);
        if (g.getCurrentAmount().signum() > 0) {
            addContribution(g, g.getCurrentAmount(), time.now(), "Starting amount");
            alerts.checkMilestones(g);
        }
        return GoalDto.of(goals.saveAndFlush(g));
    }

    @Transactional
    public GoalDto update(Long userId, Long id, Save r) {
        SavingsGoal g = owned(userId, id);
        apply(g, r);
        alerts.checkMilestones(g);
        return GoalDto.of(goals.saveAndFlush(g));
    }

    private static void apply(SavingsGoal g, Save r) {
        if (r.getName() != null) g.setName(r.getName());
        if (r.getTargetAmount() != null) g.setTargetAmount(Money.scale(r.getTargetAmount()));
        if (r.getCurrentAmount() != null) g.setCurrentAmount(Money.scale(r.getCurrentAmount()));
        if (r.isTargetDateSent()) g.setTargetDate(r.getTargetDate());
        if (r.getDescription() != null) g.setDescription(r.getDescription());
    }

    private SavingsGoal owned(Long userId, Long id) {
        return goals.lock(id, userId).orElseThrow(() -> ApiException.notFound("Goal not found"));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        goals.delete(owned(userId, id)); // contributions go with it (ON DELETE CASCADE)
    }

    @Transactional
    public Contributed contribute(Long userId, Long id, NewContribution r) {
        SavingsGoal g = owned(userId, id);
        BigDecimal amount = Money.scale(r.amount());
        SavingsContribution c = addContribution(g, amount, r.contributionDate() == null ? time.now() : r.contributionDate(), r.note() == null ? "" : r.note().trim());
        g.setCurrentAmount(g.getCurrentAmount().add(amount));
        alerts.checkMilestones(g);
        return new Contributed(GoalDto.of(goals.saveAndFlush(g)), ContributionDto.of(c));
    }

    private SavingsContribution addContribution(SavingsGoal g, BigDecimal amount, Instant date, String note) {
        SavingsContribution c = new SavingsContribution();
        c.setUserId(g.getUserId());
        c.setGoalId(g.getId());
        c.setAmount(amount);
        c.setContributionDate(date);
        c.setNote(note);
        return contributions.save(c);
    }
}
