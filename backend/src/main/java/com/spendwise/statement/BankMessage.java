package com.spendwise.statement;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** A message already handled. Holds a fingerprint, never the text. */
@Getter
@Setter
@Entity
@Table(name = "bank_messages")
class BankMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private String fingerprint;
    private Long transactionId;
    private Instant createdAt;
}
