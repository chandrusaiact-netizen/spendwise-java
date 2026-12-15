package com.spendwise.statement;

import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/statements")
@RequiredArgsConstructor
class StatementController {
    private final StatementService service;

    @PostMapping("/check")
    ApiResponse<List<StatementService.Checked>> check(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody StatementRequests.Rows body) {
        return ApiResponse.ok(service.check(me.id(), body.rows()));
    }

    @PostMapping("/import")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<StatementService.Result> save(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody StatementRequests.Rows body) {
        if (body.rows().stream().anyMatch(r -> r.category() == null)) throw ApiException.invalid("category", "Every transaction needs a category");
        return ApiResponse.ok(service.save(me.id(), body.rows()), "Statement imported");
    }
}
