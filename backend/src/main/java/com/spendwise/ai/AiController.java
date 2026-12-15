package com.spendwise.ai;

import com.spendwise.ai.AiProvider.Message;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.Validation;
import com.spendwise.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
class AiController {
    private final AiService ai;
    private final SpendingReview reviews;

    record Turn(@NotNull @Pattern(regexp = "user|assistant") String role, @NotNull @Size(max = 4000) String content) {
    }

    record Chat(@NotNull(message = "Message is required") @Size(min = 1, max = 1000, message = "Message must be 1 to 1000 characters") String message,
                @Size(max = 10) List<@NotNull @Valid Turn> history) {
        Chat {
            message = Validation.trim(message);
            history = history == null ? List.of() : history;
        }
    }

    @PostMapping("/chat")
    ApiResponse<AiService.Reply> chat(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody Chat body) {
        return ApiResponse.ok(ai.chat(me.id(), body.message(), body.history().stream().map(t -> new Message(t.role(), t.content())).toList()));
    }

    @GetMapping("/insights")
    ApiResponse<AiService.Insights> insights(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(ai.insights(me.id()));
    }

    @GetMapping("/review")
    ApiResponse<SpendingReview.Review> review(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return ApiResponse.ok(reviews.review(me.id(), from, to));
    }
}
