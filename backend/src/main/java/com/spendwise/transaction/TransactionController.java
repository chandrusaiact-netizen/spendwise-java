package com.spendwise.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendwise.common.ApiResponse;
import com.spendwise.common.Categories;
import com.spendwise.common.Validation.Create;
import com.spendwise.receipt.ImageStore;
import com.spendwise.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
class TransactionController {
    private final TransactionService service;
    private final ImageStore images;

    record CategoryDto(@JsonProperty("_id") String id, String name, String type) {
        static CategoryDto of(Category c) {
            return new CategoryDto(String.valueOf(c.getId()), c.getName(), c.getType());
        }
    }

    record CategoryLists(List<String> income, List<String> expense, List<CategoryDto> custom, List<String> paymentMethods) {
    }

    @GetMapping("/categories")
    ApiResponse<CategoryLists> categories(@AuthenticationPrincipal AuthUser me) {
        List<Category> custom = service.customCategories(me.id());
        return ApiResponse.ok(new CategoryLists(merge(Categories.INCOME, custom, "income"), merge(Categories.EXPENSE, custom, "expense"),
                custom.stream().map(CategoryDto::of).toList(), Categories.PAYMENT_METHODS));
    }

    private static List<String> merge(List<String> builtIn, List<Category> custom, String type) {
        return Stream.concat(builtIn.stream(), custom.stream().filter(c -> c.getType().equals(type)).map(Category::getName)).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<CategoryDto> createCategory(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody TransactionRequests.NewCategory body) {
        return ApiResponse.ok(CategoryDto.of(service.createCategory(me.id(), body)), "Category created");
    }

    @DeleteMapping("/categories/{id}")
    ApiResponse<ApiResponse.Deleted> deleteCategory(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.deleteCategory(me.id(), id);
        return ApiResponse.deleted(id, "Category deleted. Existing transactions keep their category name.");
    }

    @GetMapping
    ApiResponse<List<TransactionDto>> list(@AuthenticationPrincipal AuthUser me, @Valid @ModelAttribute TransactionRequests.Query q) {
        Page<TransactionDto> page = service.list(me.id(), q);
        return ApiResponse.withMeta(page.getContent(), ApiResponse.PageMeta.of(q.page(), q.limit(), page.getTotalElements()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<TransactionDto> create(@AuthenticationPrincipal AuthUser me, @Validated(Create.class) @RequestBody TransactionRequests.Save body) {
        return ApiResponse.ok(service.create(me.id(), body), "Transaction added");
    }

    @GetMapping("/{id}")
    ApiResponse<TransactionDto> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me.id(), id));
    }

    @PutMapping("/{id}")
    ApiResponse<TransactionDto> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody TransactionRequests.Save body) {
        return ApiResponse.ok(service.update(me.id(), id, body), "Transaction updated");
    }

    @DeleteMapping("/{id}")
    ApiResponse<ApiResponse.Deleted> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.delete(me.id(), id);
        return ApiResponse.deleted(id, "Transaction deleted");
    }

    @PostMapping("/{id}/receipt")
    ApiResponse<TransactionDto> attach(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @RequestPart("receipt") MultipartFile receipt) {
        return ApiResponse.ok(service.attach(me.id(), id, receipt), "Receipt attached");
    }

    @GetMapping("/{id}/receipt")
    ResponseEntity<FileSystemResource> receipt(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return images.serve(service.attachment(me.id(), id));
    }
}
