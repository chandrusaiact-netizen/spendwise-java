package com.spendwise.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationRepository notifications;
    private final AlertService alerts;

    public record NotificationDto(@JsonProperty("_id") String id, String title, String message, String type, @JsonProperty("isRead") boolean isRead, String link, Instant createdAt) {
        static NotificationDto of(Notification n) {
            return new NotificationDto(String.valueOf(n.getId()), n.getTitle(), n.getMessage(), n.getType(), n.isRead(), n.getLink(), n.getCreatedAt());
        }
    }

    record Meta(int page, int limit, long total, long totalPages, long unread) {
    }

    public record Updated(int updated) {
    }

    @GetMapping
    ApiResponse<List<NotificationDto>> list(@AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int limit, @RequestParam(defaultValue = "false") boolean unread) {
        alerts.refresh(me.id());
        int size = Math.clamp(limit, 1, 50);
        PageRequest p = PageRequest.of(Math.max(1, page) - 1, size);
        Page<Notification> found = unread ? notifications.findByUserIdAndReadFalseOrderByCreatedAtDescIdDesc(me.id(), p) : notifications.findByUserIdOrderByCreatedAtDescIdDesc(me.id(), p);
        return ApiResponse.withMeta(found.map(NotificationDto::of).getContent(),
                new Meta(Math.max(1, page), size, found.getTotalElements(), Math.max(1, found.getTotalPages()), notifications.countByUserIdAndReadFalse(me.id())));
    }

    @PatchMapping("/read-all")
    @Transactional
    public ApiResponse<Updated> markAllRead(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(new Updated(notifications.markAllRead(me.id())));
    }

    @PatchMapping("/{id}/read")
    @Transactional
    public ApiResponse<NotificationDto> markRead(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        Notification n = owned(me, id);
        n.setRead(true);
        return ApiResponse.ok(NotificationDto.of(n));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        notifications.delete(owned(me, id));
        return ApiResponse.deleted(id, null);
    }

    private Notification owned(AuthUser me, Long id) {
        return notifications.findByIdAndUserId(id, me.id()).orElseThrow(() -> ApiException.notFound("Notification not found"));
    }
}
