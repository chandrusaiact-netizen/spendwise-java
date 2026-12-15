package com.spendwise.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.common.Validation;
import com.spendwise.common.Validation.Create;
import com.spendwise.report.FinanceService;
import com.spendwise.security.AuthUser;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionDto;
import com.spendwise.transaction.TransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {
    private final SubscriptionRepository subscriptions;
    private final TransactionService transactions;
    private final FinanceService finance;
    private final AppTime time;

    public record Save(
            @NotNull(groups = Create.class, message = "Name is required") @Size(min = 1, max = 80, message = "Name must be 1 to 80 characters") String name,
            @NotNull(groups = Create.class, message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be greater than 0") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal amount,
            @NotNull(groups = Create.class, message = "Billing cycle is required") @Pattern(regexp = Validation.CYCLE, message = "Unknown billing cycle") String billingCycle,
            @NotNull(groups = Create.class, message = "Category is required") @Size(min = 1, max = 40, message = "Category must be 1 to 40 characters") String category,
            @NotNull(groups = Create.class, message = "Next payment date is required") Instant nextPaymentDate,
            @NotNull(groups = Create.class, message = "Start date is required") Instant startDate,
            @Pattern(regexp = "active|paused|cancelled", message = "Unknown status") String status,
            @Size(max = 300, message = "Description is too long") String description) {
        public Save {
            name = Validation.trim(name);
            category = Validation.trim(category);
            description = Validation.trim(description);
        }
    }

    public record SubscriptionDto(@JsonProperty("_id") String id, String userId, String name, BigDecimal amount, String billingCycle, String category,
                                  Instant nextPaymentDate, Instant startDate, String status, String description, Instant createdAt, Instant updatedAt) {
        static SubscriptionDto of(Subscription s) {
            return new SubscriptionDto(String.valueOf(s.getId()), String.valueOf(s.getUserId()), s.getName(), s.getAmount(), s.getBillingCycle(), s.getCategory(),
                    s.getNextPaymentDate(), s.getStartDate(), s.getStatus(), s.getDescription(), s.getCreatedAt(), s.getUpdatedAt());
        }
    }

    public record Paid(SubscriptionDto subscription, TransactionDto transaction) {
    }

    @GetMapping
    ApiResponse<List<SubscriptionDto>> list(@AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "30") int days) {
        List<SubscriptionDto> items = subscriptions.findByUserIdOrderByStatusAscNextPaymentDateAsc(me.id()).stream().map(SubscriptionDto::of).toList();
        return ApiResponse.withMeta(items, finance.subscriptionSummary(me.id(), Math.clamp(days, 1, 366)));
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SubscriptionDto> create(@AuthenticationPrincipal AuthUser me, @Validated(Create.class) @RequestBody Save r) {
        Subscription s = new Subscription();
        s.setUserId(me.id());
        return ApiResponse.ok(save(s, r), "Subscription added");
    }

    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<SubscriptionDto> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody Save r) {
        return ApiResponse.ok(save(subscriptions.findByIdAndUserId(id, me.id()).orElseThrow(SubscriptionController::missing), r), "Subscription updated");
    }

    private SubscriptionDto save(Subscription s, Save r) {
        if (r.name() != null) s.setName(r.name());
        if (r.amount() != null) s.setAmount(Money.scale(r.amount()));
        if (r.billingCycle() != null) s.setBillingCycle(r.billingCycle());
        if (r.category() != null) s.setCategory(r.category());
        if (r.nextPaymentDate() != null) s.setNextPaymentDate(r.nextPaymentDate());
        if (r.startDate() != null) s.setStartDate(r.startDate());
        if (r.status() != null) s.setStatus(r.status());
        if (r.description() != null) s.setDescription(r.description());
        return SubscriptionDto.of(subscriptions.saveAndFlush(s));
    }

    private static ApiException missing() {
        return ApiException.notFound("Subscription not found");
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        subscriptions.delete(subscriptions.findByIdAndUserId(id, me.id()).orElseThrow(SubscriptionController::missing));
        return ApiResponse.deleted(id, "Subscription deleted");
    }

    /** The user says they paid: record the expense and move the due date one cycle on. No real payment happens. */
    @PostMapping("/{id}/mark-paid")
    @Transactional
    public ApiResponse<Paid> markPaid(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        Subscription s = subscriptions.lock(id, me.id()).orElseThrow(SubscriptionController::missing);
        Transaction t = new Transaction();
        t.setUserId(me.id());
        t.setTitle(s.getName());
        t.setAmount(s.getAmount());
        t.setType("expense");
        t.setCategory(s.getCategory());
        t.setOccurredAt(s.getNextPaymentDate().isAfter(time.now()) ? time.now() : s.getNextPaymentDate());
        t.setPaymentMethod("Other");
        t.setDescription(s.getBillingCycle() + " subscription payment");
        s.setNextPaymentDate(time.advance(s.getNextPaymentDate(), s.getBillingCycle()));
        TransactionDto saved = transactions.save(t);
        return ApiResponse.ok(new Paid(SubscriptionDto.of(subscriptions.saveAndFlush(s)), saved), "Payment recorded. Next due " + time.longDate(s.getNextPaymentDate()));
    }
}
