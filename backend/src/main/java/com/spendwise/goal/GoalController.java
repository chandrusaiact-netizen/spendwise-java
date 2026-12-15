package com.spendwise.goal;

import com.spendwise.common.ApiResponse;
import com.spendwise.common.Validation.Create;
import com.spendwise.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/goals")
@RequiredArgsConstructor
class GoalController {
    private final GoalService service;

    @GetMapping
    ApiResponse<List<GoalService.GoalView>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.list(me.id()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<GoalService.GoalDto> create(@AuthenticationPrincipal AuthUser me, @Validated(Create.class) @RequestBody GoalService.Save body) {
        return ApiResponse.ok(service.create(me.id(), body), "Goal created");
    }

    @PutMapping("/{id}")
    ApiResponse<GoalService.GoalDto> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody GoalService.Save body) {
        return ApiResponse.ok(service.update(me.id(), id, body), "Goal updated");
    }

    @DeleteMapping("/{id}")
    ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.delete(me.id(), id);
        return ApiResponse.deleted(id, "Goal deleted");
    }

    @PostMapping("/{id}/contributions")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<GoalService.Contributed> contribute(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody GoalService.NewContribution body) {
        return ApiResponse.ok(service.contribute(me.id(), id, body), "Contribution added");
    }
}
