package com.spendwise.receipt;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReceiptScanRepository extends JpaRepository<ReceiptScan, Long> {
    List<ReceiptScan> findTop20ByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<ReceiptScan> findByIdAndUserId(Long id, Long userId);

    /** Locks the scan so pressing Save twice creates one transaction, not two. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReceiptScan r where r.id = :id and r.userId = :userId")
    Optional<ReceiptScan> lock(Long id, Long userId);
}
