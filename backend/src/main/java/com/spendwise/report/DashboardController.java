package com.spendwise.report;

import com.spendwise.common.ApiResponse;
import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.security.AuthUser;
import com.spendwise.transaction.TransactionDto;
import com.spendwise.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
class DashboardController {
    private final FinanceService finance;
    private final TransactionRepository transactions;
    private final UpcomingService upcoming;
    private final AppTime time;

    record Charts(List<FinanceService.Bucket> trend, String granularity, List<FinanceService.CategoryTotal> expenseCategories,
                  List<FinanceService.CategoryTotal> incomeCategories, DateRange range) {
    }

    @GetMapping("/summary")
    ApiResponse<FinanceService.Summary> summary(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String period,
                                                @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return ApiResponse.ok(finance.summary(me.id(), time.resolve(period, from, to)));
    }

    @GetMapping("/charts")
    ApiResponse<Charts> charts(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String period,
                               @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        DateRange r = time.resolve(period, from, to);
        FinanceService.Trend t = finance.trend(me.id(), r);
        return ApiResponse.ok(new Charts(t.buckets(), t.granularity(), finance.categories(me.id(), r, "expense"), finance.categories(me.id(), r, "income"), r));
    }

    @GetMapping("/recent-transactions")
    ApiResponse<List<TransactionDto>> recent(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String period,
                                             @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                             @RequestParam(defaultValue = "6") int limit) {
        DateRange r = time.resolve(period, from, to);
        return ApiResponse.ok(transactions.recent(me.id(), r.start(), r.end(), Limit.of(Math.clamp(limit, 1, 20))).stream().map(TransactionDto::of).toList());
    }

    @GetMapping("/upcoming")
    ApiResponse<UpcomingService.Upcoming> upcoming(@AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(upcoming.upcoming(me.id(), Math.clamp(days, 1, 90)));
    }
}
