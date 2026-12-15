package com.spendwise.transaction;

import com.spendwise.common.Validation;
import com.spendwise.common.Validation.Create;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class TransactionRequests {
    private TransactionRequests() {
    }

    public record Save(
            @NotNull(groups = Create.class, message = "Title is required") @Size(min = 1, max = 100, message = "Title must be 1 to 100 characters") String title,
            @NotNull(groups = Create.class, message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be greater than 0") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal amount,
            @NotNull(groups = Create.class, message = "Type is required") @Pattern(regexp = Validation.TYPE, message = "Type must be income or expense") String type,
            @NotNull(groups = Create.class, message = "Category is required") @Size(min = 1, max = 40, message = "Category must be 1 to 40 characters") String category,
            @NotNull(groups = Create.class, message = "Date is required") Instant date,
            @Pattern(regexp = Validation.METHOD, message = "Unknown payment method") String paymentMethod,
            @Size(max = 500, message = "Description is too long") String description) {
        public Save {
            title = Validation.trim(title);
            category = Validation.trim(category);
            description = Validation.trim(description);
        }
    }

    public record NewCategory(
            @NotNull(message = "Name is required") @Size(min = 1, max = 40, message = "Name must be 1 to 40 characters") String name,
            @NotNull(message = "Type is required") @Pattern(regexp = Validation.TYPE, message = "Type must be income or expense") String type) {
        public NewCategory {
            name = Validation.trim(name);
        }
    }

    /** Filters for the list and the CSV export. */
    public record Query(
            @Min(1) Integer page,
            @Min(1) @Max(100) Integer limit,
            @Size(max = 100) String search,
            @Pattern(regexp = Validation.TYPE, message = "Invalid type") String type,
            @Size(max = 40) String category,
            String from,
            String to,
            @Pattern(regexp = "date|amount|title|createdAt", message = "Invalid sort") String sortBy,
            @Pattern(regexp = "asc|desc", message = "Invalid order") String order) {
        public Query {
            page = page == null ? 1 : page;
            limit = limit == null ? 10 : limit;
            sortBy = sortBy == null ? "date" : sortBy;
            order = order == null ? "desc" : order;
        }
    }
}
