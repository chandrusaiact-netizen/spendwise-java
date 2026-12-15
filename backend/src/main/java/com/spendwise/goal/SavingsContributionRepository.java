package com.spendwise.goal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface SavingsContributionRepository extends JpaRepository<SavingsContribution, Long> {
    List<SavingsContribution> findByUserIdOrderByContributionDateDescIdDesc(Long userId);

    @Query("select coalesce(sum(c.amount), 0) from SavingsContribution c where c.userId = :userId")
    BigDecimal total(Long userId);

    @Query("select coalesce(sum(c.amount), 0) from SavingsContribution c where c.userId = :userId and c.contributionDate >= :start and c.contributionDate < :end")
    BigDecimal total(Long userId, Instant start, Instant end);
}
