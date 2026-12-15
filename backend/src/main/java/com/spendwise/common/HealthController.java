package com.spendwise.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
class HealthController {
    record Health(String status, Instant time) {
    }

    @GetMapping("/api/health")
    ApiResponse<Health> health() {
        return ApiResponse.ok(new Health("ok", Instant.now()));
    }
}
