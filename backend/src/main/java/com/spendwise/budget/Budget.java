package com.spendwise.budget;

import com.spendwise.common.Audited;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "budgets")
public class Budget extends Audited {
    private Long userId;
    private String category;
    private BigDecimal limitAmount;
    private int budgetMonth;
    private int budgetYear;
}
