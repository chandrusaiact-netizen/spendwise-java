package com.spendwise.budget;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.common.Validation;
import com.spendwise.common.Validation.Create;
import com.spendwise.notification.AlertService;
import com.spendwise.report.FinanceService;
import com.spendwise.report.FinanceService.BudgetStatus;
import com.spendwise.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/budgets")
@RequiredArgsConstructor
public class BudgetController {
    private final BudgetRepository budgets;
    private final FinanceService finance;
    private final AlertService alerts;
    private final AppTime time;

    public record Save(
            @NotNull(groups = Create.class, message = "Category is required") @Size(min = 1, max = 40, message = "Category must be 1 to 40 characters") String category,
            @NotNull(groups = Create.class, message = "Limit is required") @DecimalMin(value = "1", message = "Limit must be at least 1") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal limit,
            @NotNull(groups = Create.class, message = "Month is required") @Min(1) @Max(12) Integer month,
            @NotNull(groups = Create.class, message = "Year is required") @Min(2000) @Max(2100) Integer year) {
        public Save {
            category = Validation.trim(category);
        }
    }

    public record MonthQuery(@Min(1) @Max(12) Integer month, @Min(2000) @Max(2100) Integer year) {
    }

    public record MonthBody(@NotNull @Min(1) @Max(12) Integer month, @NotNull @Min(2000) @Max(2100) Integer year) {
    }

    public record BudgetDto(@JsonProperty("_id") String id, String userId, String category, BigDecimal limit, int month, int year) {
        static BudgetDto of(Budget b) {
            return new BudgetDto(String.valueOf(b.getId()), String.valueOf(b.getUserId()), b.getCategory(), b.getLimitAmount(), b.getBudgetMonth(), b.getBudgetYear());
        }
    }

    record Meta(int month, int year, double totalLimit, double totalSpent) {
    }

    record Copied(int copied) {
    }

    @GetMapping
    ApiResponse<List<BudgetStatus>> list(@AuthenticationPrincipal AuthUser me, @Valid @ModelAttribute MonthQuery q) {
        int month = q.month() == null ? time.today().getMonthValue() : q.month();
        int year = q.year() == null ? time.today().getYear() : q.year();
        List<BudgetStatus> items = finance.budgetStatus(me.id(), month, year);
        double limit = items.stream().mapToDouble(BudgetStatus::limit).sum();
        double spent = items.stream().mapToDouble(BudgetStatus::spent).sum();
        return ApiResponse.withMeta(items, new Meta(month, year, Money.round2(limit), Money.round2(spent)));
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BudgetDto> create(@AuthenticationPrincipal AuthUser me, @Validated(Create.class) @RequestBody Save r) {
        Budget b = new Budget();
        b.setUserId(me.id());
        return ApiResponse.ok(save(b, r), "Budget created");
    }

    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<BudgetDto> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody Save r) {
        return ApiResponse.ok(save(owned(me, id), r), "Budget updated");
    }

    private BudgetDto save(Budget b, Save r) {
        String category = r.category() == null ? b.getCategory() : r.category();
        int month = r.month() == null ? b.getBudgetMonth() : r.month();
        int year = r.year() == null ? b.getBudgetYear() : r.year();
        budgets.findByUserIdAndCategoryAndBudgetMonthAndBudgetYear(b.getUserId(), category, month, year)
                .filter(other -> !other.getId().equals(b.getId()))
                .ifPresent(other -> {
                    throw ApiException.conflict("A " + category + " budget already exists for that month");
                });
        b.setCategory(category);
        b.setBudgetMonth(month);
        b.setBudgetYear(year);
        if (r.limit() != null) b.setLimitAmount(Money.scale(r.limit()));
        budgets.saveAndFlush(b);
        alerts.checkBudget(b.getUserId(), category, time.noon(LocalDate.of(year, month, 15)));
        return BudgetDto.of(b);
    }

    private Budget owned(AuthUser me, Long id) {
        return budgets.findByIdAndUserId(id, me.id()).orElseThrow(() -> ApiException.notFound("Budget not found"));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        budgets.delete(owned(me, id));
        return ApiResponse.deleted(id, "Budget deleted");
    }

    /** Copies last month's budgets, skipping categories that already have one. */
    @PostMapping("/copy-previous")
    @Transactional
    public ApiResponse<Copied> copyPrevious(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody MonthBody r) {
        LocalDate previous = LocalDate.of(r.year(), r.month(), 1).minusMonths(1);
        int copied = 0;
        for (Budget old : budgets.findByUserIdAndBudgetMonthAndBudgetYearOrderByCategory(me.id(), previous.getMonthValue(), previous.getYear())) {
            if (budgets.findByUserIdAndCategoryAndBudgetMonthAndBudgetYear(me.id(), old.getCategory(), r.month(), r.year()).isPresent()) continue;
            Budget b = new Budget();
            b.setUserId(me.id());
            b.setCategory(old.getCategory());
            b.setLimitAmount(old.getLimitAmount());
            b.setBudgetMonth(r.month());
            b.setBudgetYear(r.year());
            budgets.save(b);
            copied++;
        }
        return ApiResponse.ok(new Copied(copied), copied > 0 ? "Copied " + copied + " budget(s) from last month" : "Nothing to copy");
    }
}
