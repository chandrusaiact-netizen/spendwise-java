package com.spendwise.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable page);

    Page<Notification> findByUserIdAndReadFalseOrderByCreatedAtDescIdDesc(Long userId, Pageable page);

    long countByUserIdAndReadFalse(Long userId);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("update Notification n set n.read = true where n.userId = :userId and n.read = false")
    int markAllRead(Long userId);

    /** IGNORE skips the insert when this alert (same dedupe key) was already sent. */
    @Modifying
    @Query(nativeQuery = true, value = "insert ignore into notifications (user_id, title, message, type, is_read, link, dedupe_key, created_at) "
            + "values (:userId, :title, :message, :type, false, :link, :dedupeKey, :createdAt)")
    int insertOnce(Long userId, String title, String message, String type, String link, String dedupeKey, Instant createdAt);
}
