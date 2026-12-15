package com.spendwise.progress;

import com.spendwise.common.ApiResponse;
import com.spendwise.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/progress")
@RequiredArgsConstructor
class ProgressController {
    private final ProgressService service;

    @GetMapping
    ApiResponse<ProgressService.Progress> get(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.get(me.id()));
    }
}
