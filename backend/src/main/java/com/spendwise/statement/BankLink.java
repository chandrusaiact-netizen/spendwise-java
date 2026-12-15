package com.spendwise.statement;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** The user's private link for live updates. */
@Getter
@Setter
@Entity
@Table(name = "bank_links")
class BankLink {
    @Id
    private Long userId;
    private String tokenHash;
    private Instant createdAt;
    private Instant lastReceivedAt;
    private String lastResult;
    private Long lastTransactionId;
}
