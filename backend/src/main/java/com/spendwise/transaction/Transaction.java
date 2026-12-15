package com.spendwise.transaction;

import com.spendwise.common.Audited;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "transactions")
public class Transaction extends Audited {
    private Long userId;
    private String title;
    private BigDecimal amount;
    private String type;
    private String category;
    private Instant occurredAt;
    private String paymentMethod = "Cash";
    private String description = "";
    private String receiptUrl;
    private String attachmentFile;
    private Long receiptScanId;
    private String bankRef;
}
