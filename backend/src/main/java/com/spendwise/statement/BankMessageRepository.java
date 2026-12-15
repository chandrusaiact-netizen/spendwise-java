package com.spendwise.statement;

import com.spendwise.transaction.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

interface BankMessageRepository extends JpaRepository<BankMessage, Long> {
    boolean existsByUserIdAndFingerprint(Long userId, String fingerprint);

    /** Payments saved from messages since the given time. */
    @Query("select t from Transaction t, BankMessage m where m.userId = :userId and m.createdAt >= :since and t.id = m.transactionId and t.userId = :userId")
    List<Transaction> savedSince(Long userId, Instant since);

    @Modifying
    @Query("delete from BankMessage m where m.userId = :userId and m.createdAt < :before")
    void forget(Long userId, Instant before);
}
