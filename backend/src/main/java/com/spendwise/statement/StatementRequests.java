package com.spendwise.statement;

import com.spendwise.common.Validation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

final class StatementRequests {
    static final int MAX_ROWS = 1000;

    private StatementRequests() {
    }

    /** One line of a statement. The category is only needed when saving. */
    record Row(
            @NotBlank(message = "Title is required") @Size(max = 100, message = "Title must be 1 to 100 characters") String title,
            @NotNull(message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be greater than 0") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal amount,
            @NotNull(message = "Type is required") @Pattern(regexp = Validation.TYPE, message = "Type must be income or expense") String type,
            @NotNull(message = "Date is required") Instant date,
            @Size(min = 1, max = 40, message = "Category must be 1 to 40 characters") String category,
            @Pattern(regexp = Validation.METHOD, message = "Unknown payment method") String paymentMethod,
            @Size(max = 500, message = "Description is too long") String description,
            @Size(max = 40, message = "Reference is too long") String reference) {
        Row {
            title = Validation.trim(title);
            category = Validation.trim(category);
            description = Validation.trim(description);
            reference = reference == null || reference.isBlank() ? null : reference.trim();
        }
    }

    record Rows(@NotEmpty(message = "Choose at least one transaction") @Size(max = MAX_ROWS, message = "Import up to 1,000 transactions at a time") List<@NotNull @Valid Row> rows) {
    }
}
