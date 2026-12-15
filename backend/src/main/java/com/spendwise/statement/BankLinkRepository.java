package com.spendwise.statement;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

interface BankLinkRepository extends JpaRepository<BankLink, Long> {
    /** Locked, so two messages that arrive together are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from BankLink l where l.tokenHash = :hash")
    Optional<BankLink> lockByHash(String hash);
}
