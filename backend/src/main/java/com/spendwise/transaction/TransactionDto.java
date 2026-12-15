package com.spendwise.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionDto(
        @JsonProperty("_id") String id, String userId, String title, BigDecimal amount, String type, String category,
        Instant date, String paymentMethod, String description, String receiptUrl, String receiptScanId,
        Instant createdAt, Instant updatedAt) {

    public static TransactionDto of(Transaction t) {
        return new TransactionDto(String.valueOf(t.getId()), String.valueOf(t.getUserId()), t.getTitle(), t.getAmount(), t.getType(),
                t.getCategory(), t.getOccurredAt(), t.getPaymentMethod(), t.getDescription(), t.getReceiptUrl(),
                t.getReceiptScanId() == null ? null : String.valueOf(t.getReceiptScanId()), t.getCreatedAt(), t.getUpdatedAt());
    }
}
