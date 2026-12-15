package com.spendwise.subscription;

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
@Table(name = "subscriptions")
public class Subscription extends Audited {
    private Long userId;
    private String name;
    private BigDecimal amount;
    private String billingCycle;
    private String category;
    private Instant nextPaymentDate;
    private Instant startDate;
    private String status = "active";
    private String description = "";
}
