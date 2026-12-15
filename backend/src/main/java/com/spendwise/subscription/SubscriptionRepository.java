package com.spendwise.subscription;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    List<Subscription> findByUserIdOrderByStatusAscNextPaymentDateAsc(Long userId);

    List<Subscription> findByUserIdAndStatusOrderByNextPaymentDate(Long userId, String status);

    List<Subscription> findByStatusAndNextPaymentDateBefore(String status, Instant before);

    List<Subscription> findByUserIdAndStatusAndNextPaymentDateBefore(Long userId, String status, Instant before);

    Optional<Subscription> findByIdAndUserId(Long id, Long userId);

    /** Locks the row so a double click on "paid" can't record the same payment twice at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id = :id and s.userId = :userId")
    Optional<Subscription> lock(Long id, Long userId);
}
