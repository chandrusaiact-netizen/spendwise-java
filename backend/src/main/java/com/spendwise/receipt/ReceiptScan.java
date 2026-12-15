package com.spendwise.receipt;

import com.spendwise.common.Audited;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "receipt_scans")
public class ReceiptScan extends Audited {
    private Long userId;
    private String storedFile;
    private String mimeType;
    private String merchant;
    private Instant receiptDate;
    private BigDecimal total;
    private String suggestedCategory;
    private String rawText;
    private Double confidence;
    /** needs_review | confirmed | failed */
    private String status;
    private String error;
    private Long transactionId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "receipt_items", joinColumns = @JoinColumn(name = "receipt_id"))
    @OrderColumn(name = "position")
    private List<Item> items = new ArrayList<>();

    @Embeddable
    public record Item(String name, BigDecimal amount) {
    }

    public String imageUrl() {
        return "/api/receipts/" + getId() + "/image";
    }
}
