package com.spendwise.report;

import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.AppTime;
import com.spendwise.common.DateRange;
import com.spendwise.common.Money;
import com.spendwise.security.AuthUser;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionDto;
import com.spendwise.transaction.TransactionRepository;
import com.spendwise.transaction.TransactionRequests;
import com.spendwise.transaction.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {
    private final FinanceService finance;
    private final TransactionService service;
    private final TransactionRepository transactions;
    private final AppTime time;

    record Change(Double income, Double expense, Double savings) {
    }

    record Report(DateRange range, FinanceService.Totals totals, FinanceService.Totals previous, Change change, double averageDailyExpense,
                  FinanceService.CategoryTotal topExpenseCategory, List<FinanceService.CategoryTotal> expenseCategories,
                  List<FinanceService.CategoryTotal> incomeCategories, List<FinanceService.Bucket> trend, String granularity, List<TransactionDto> largestExpenses) {
    }

    record CategoryReport(DateRange range, String type, List<FinanceService.CategoryTotal> categories) {
    }

    @GetMapping("/summary")
    ApiResponse<Report> summary(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String period,
                                @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        DateRange r = time.resolve(period, from, to);
        FinanceService.Totals now = finance.totals(me.id(), r);
        FinanceService.Totals before = finance.totals(me.id(), time.previous(r));
        List<FinanceService.CategoryTotal> expense = finance.categories(me.id(), r, "expense");
        FinanceService.Trend t = finance.trend(me.id(), r);
        int days = Math.max(1, Math.min(time.daysBetween(r.start(), r.end()), time.daysBetween(r.start(), time.now()) + 1));
        return ApiResponse.ok(new Report(r, now, before,
                new Change(FinanceService.percentChange(now.totalIncome(), before.totalIncome()), FinanceService.percentChange(now.totalExpense(), before.totalExpense()),
                        FinanceService.percentChange(now.netSavings(), before.netSavings())),
                Money.round2(now.totalExpense() / days), expense.isEmpty() ? null : expense.getFirst(), expense, finance.categories(me.id(), r, "income"),
                t.buckets(), t.granularity(), transactions.largestExpenses(me.id(), r.start(), r.end(), Limit.of(5)).stream().map(TransactionDto::of).toList()));
    }

    @GetMapping("/monthly")
    ApiResponse<FinanceService.YearReport> monthly(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) Integer year) {
        if (year != null && (year < 1971 || year > 2100)) throw ApiException.invalid("year", "Invalid year");
        return ApiResponse.ok(finance.year(me.id(), year == null ? time.today().getYear() : year));
    }

    @GetMapping("/categories")
    ApiResponse<CategoryReport> categories(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String period,
                                           @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                           @RequestParam(defaultValue = "expense") String type) {
        DateRange r = time.resolve(period, from, to);
        String kind = "income".equals(type) ? "income" : "expense";
        return ApiResponse.ok(new CategoryReport(r, kind, finance.categories(me.id(), r, kind)));
    }

    /** Quotes special characters and stops a title like "=HYPERLINK(...)" running as a spreadsheet formula. */
    public static String csvCell(String value) {
        String s = value == null ? "" : value;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return s.matches("(?s).*[\",\n\r].*") ? '"' + s.replace("\"", "\"\"") + '"' : s;
    }

    @GetMapping("/export")
    ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthUser me, @Valid @ModelAttribute TransactionRequests.Query q) {
        StringBuilder csv = new StringBuilder("﻿Date,Title,Type,Category,Amount,Payment Method,Description");
        for (Transaction t : service.export(me.id(), q)) {
            csv.append("\r\n").append(Stream.of(time.dateOf(t.getOccurredAt()).toString(), t.getTitle(), t.getType(), t.getCategory(),
                    t.getAmount().toPlainString(), t.getPaymentMethod(), t.getDescription()).map(ReportController::csvCell).collect(Collectors.joining(",")));
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=utf-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("spendwise-transactions-" + time.today() + ".csv").build().toString())
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }
}
