package com.spendwise.receipt;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.Money;
import com.spendwise.common.Validation;
import com.spendwise.security.AuthUser;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionDto;
import com.spendwise.transaction.TransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Photo → text → review → confirm. A scan never becomes a transaction until the user confirms it. */
@RestController
@RequestMapping("/api/receipts")
@RequiredArgsConstructor
public class ReceiptController {
    private final ReceiptScanRepository scans;
    private final TransactionService transactions;
    private final ReceiptParser parser;
    private final ImageStore images;

    public record Confirm(
            @NotNull(message = "Title is required") @Size(min = 1, max = 100, message = "Title must be 1 to 100 characters") String title,
            @NotNull(message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be greater than 0") @DecimalMax(value = "1000000000", message = "Amount is too large") BigDecimal amount,
            @NotNull(message = "Category is required") @Size(min = 1, max = 40, message = "Category must be 1 to 40 characters") String category,
            @NotNull(message = "Date is required") Instant date,
            @Pattern(regexp = Validation.METHOD, message = "Unknown payment method") String paymentMethod,
            @Size(max = 500, message = "Description is too long") String description) {
        public Confirm {
            title = Validation.trim(title);
            category = Validation.trim(category);
            description = Validation.trim(description);
        }
    }

    public record Extracted(String merchant, Instant date, BigDecimal total, List<ReceiptScan.Item> items, String suggestedCategory, String rawText, Double confidence) {
    }

    public record ReceiptDto(@JsonProperty("_id") String id, String imageUrl, String mimeType, Extracted extractedData, String status, String error, String transactionId, Instant createdAt) {
        static ReceiptDto of(ReceiptScan r) {
            return new ReceiptDto(String.valueOf(r.getId()), r.imageUrl(), r.getMimeType(),
                    new Extracted(r.getMerchant(), r.getReceiptDate(), r.getTotal(), List.copyOf(r.getItems()), r.getSuggestedCategory(), r.getRawText(), r.getConfidence()),
                    r.getStatus(), r.getError(), r.getTransactionId() == null ? null : String.valueOf(r.getTransactionId()), r.getCreatedAt());
        }
    }

    public record Confirmed(TransactionDto transaction, ReceiptDto receipt) {
    }

    /** The browser reads the text from the photo (Tesseract.js) and sends both; the server finds the details in it. */
    @PostMapping("/scan")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReceiptDto> scan(@AuthenticationPrincipal AuthUser me, @RequestPart("receipt") MultipartFile receipt,
                                        @RequestParam(required = false) String text, @RequestParam(required = false) Double confidence) {
        ReceiptScan r = new ReceiptScan();
        r.setUserId(me.id());
        r.setStoredFile(images.save(receipt));
        r.setMimeType(ImageStore.mimeType(r.getStoredFile()));
        if (text == null || text.isBlank()) {
            r.setStatus("failed");
            r.setError("No text could be read from this image. Try a clearer, well-lit photo, or enter the details yourself.");
        } else {
            ReceiptParser.Parsed p = parser.parse(text);
            r.setMerchant(p.merchant());
            r.setReceiptDate(p.date());
            r.setTotal(p.total());
            r.getItems().addAll(p.items());
            r.setSuggestedCategory(p.suggestedCategory());
            r.setRawText(p.rawText());
            r.setConfidence(confidence == null || !Double.isFinite(confidence) ? null : Math.clamp(confidence, 0, 100));
            r.setStatus("needs_review");
        }
        scans.saveAndFlush(r);
        return ApiResponse.ok(ReceiptDto.of(r), r.getError() != null ? r.getError() : "Receipt scanned. Please review the details.");
    }

    private ReceiptScan owned(AuthUser me, Long id) {
        return scans.findByIdAndUserId(id, me.id()).orElseThrow(() -> ApiException.notFound("Receipt not found"));
    }

    @GetMapping
    ApiResponse<List<ReceiptDto>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(scans.findTop20ByUserIdOrderByCreatedAtDescIdDesc(me.id()).stream().map(ReceiptDto::of).toList());
    }

    @GetMapping("/{id}")
    ApiResponse<ReceiptDto> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(ReceiptDto.of(owned(me, id)));
    }

    @GetMapping("/{id}/image")
    ResponseEntity<FileSystemResource> image(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return images.serve(owned(me, id).getStoredFile());
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Confirmed> confirm(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody Confirm c) {
        ReceiptScan r = scans.lock(id, me.id()).orElseThrow(() -> ApiException.notFound("Receipt not found"));
        if ("confirmed".equals(r.getStatus())) throw ApiException.conflict("This receipt has already been saved as a transaction");
        Transaction t = new Transaction();
        t.setUserId(me.id());
        t.setTitle(c.title());
        t.setAmount(Money.scale(c.amount()));
        t.setType("expense");
        t.setCategory(c.category());
        t.setOccurredAt(c.date());
        if (c.paymentMethod() != null) t.setPaymentMethod(c.paymentMethod());
        if (c.description() != null) t.setDescription(c.description());
        t.setReceiptUrl(r.imageUrl());
        t.setReceiptScanId(r.getId());
        TransactionDto saved = transactions.save(t);
        r.setStatus("confirmed");
        r.setTransactionId(t.getId());
        return ApiResponse.ok(new Confirmed(saved, ReceiptDto.of(scans.saveAndFlush(r))), "Transaction saved from receipt");
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        ReceiptScan r = owned(me, id);
        if ("confirmed".equals(r.getStatus())) return ApiResponse.deleted(id, "Receipt is linked to a transaction and was kept");
        scans.delete(r);
        images.delete(r.getStoredFile());
        return ApiResponse.deleted(id, "Receipt discarded");
    }
}
