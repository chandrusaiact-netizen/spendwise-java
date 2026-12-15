package com.spendwise.transaction;

import com.spendwise.common.ApiException;
import com.spendwise.common.AppTime;
import com.spendwise.common.Categories;
import com.spendwise.common.Money;
import com.spendwise.notification.AlertService;
import com.spendwise.receipt.ImageStore;
import com.spendwise.receipt.ReceiptScanRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class TransactionService {
    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final ReceiptScanRepository scans;
    private final AlertService alerts;
    private final ImageStore images;
    private final AppTime time;

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }

    private Specification<Transaction> filter(Long userId, TransactionRequests.Query q) {
        Instant from = time.parseQuery("from", q.from());
        Instant to = time.parseQuery("to", q.to());
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get("userId"), userId));
            if (has(q.type())) all.add(cb.equal(root.get("type"), q.type()));
            if (has(q.category())) all.add(cb.equal(root.get("category"), q.category().trim()));
            if (from != null) all.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), time.startOf(time.dateOf(from))));
            if (to != null) all.add(cb.lessThan(root.get("occurredAt"), time.startOf(time.dateOf(to).plusDays(1))));
            if (has(q.search())) {
                String like = "%" + q.search().trim().toLowerCase(Locale.ROOT).replaceAll("([!%_])", "!$1") + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like, '!'),
                        cb.like(cb.lower(root.get("description")), like, '!'),
                        cb.like(cb.lower(root.get("category")), like, '!')));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    private static Sort sort(TransactionRequests.Query q) {
        String field = "date".equals(q.sortBy()) ? "occurredAt" : q.sortBy();
        return Sort.by(Sort.Direction.fromString(q.order()), field).and(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional(readOnly = true)
    public Page<TransactionDto> list(Long userId, TransactionRequests.Query q) {
        return transactions.findAll(filter(userId, q), PageRequest.of(q.page() - 1, q.limit(), sort(q))).map(TransactionDto::of);
    }

    @Transactional(readOnly = true)
    public List<Transaction> export(Long userId, TransactionRequests.Query q) {
        return transactions.findAll(filter(userId, q), Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
    }

    /** Someone else's id simply looks like "not found". */
    private Transaction owned(Long userId, Long id) {
        return transactions.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Transaction not found"));
    }

    @Transactional(readOnly = true)
    public TransactionDto get(Long userId, Long id) {
        return TransactionDto.of(owned(userId, id));
    }

    @Transactional
    public TransactionDto create(Long userId, TransactionRequests.Save r) {
        Transaction t = new Transaction();
        t.setUserId(userId);
        apply(t, r);
        return save(t);
    }

    @Transactional
    public TransactionDto update(Long userId, Long id, TransactionRequests.Save r) {
        Transaction t = owned(userId, id);
        apply(t, r);
        return save(t);
    }

    /** Saves and checks the budget of that category. Also used for receipts and subscription payments. */
    public TransactionDto save(Transaction t) {
        transactions.saveAndFlush(t);
        if ("expense".equals(t.getType())) alerts.checkBudget(t.getUserId(), t.getCategory(), t.getOccurredAt());
        return TransactionDto.of(t);
    }

    private static void apply(Transaction t, TransactionRequests.Save r) {
        if (r.title() != null) t.setTitle(r.title());
        if (r.amount() != null) t.setAmount(Money.scale(r.amount()));
        if (r.type() != null) t.setType(r.type());
        if (r.category() != null) t.setCategory(r.category());
        if (r.date() != null) t.setOccurredAt(r.date());
        if (r.paymentMethod() != null) t.setPaymentMethod(r.paymentMethod());
        if (r.description() != null) t.setDescription(r.description());
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Transaction t = owned(userId, id);
        transactions.delete(t);
        if (t.getReceiptScanId() != null) {
            scans.findByIdAndUserId(t.getReceiptScanId(), userId).ifPresent(s -> {
                s.setStatus("needs_review");
                s.setTransactionId(null);
            });
        }
        images.delete(t.getAttachmentFile());
    }

    @Transactional
    public TransactionDto attach(Long userId, Long id, MultipartFile file) {
        Transaction t = owned(userId, id);
        String old = t.getAttachmentFile();
        t.setAttachmentFile(images.save(file));
        t.setReceiptUrl("/api/transactions/" + id + "/receipt");
        transactions.saveAndFlush(t);
        images.delete(old);
        return TransactionDto.of(t);
    }

    @Transactional(readOnly = true)
    public String attachment(Long userId, Long id) {
        String file = owned(userId, id).getAttachmentFile();
        if (file == null) throw ApiException.notFound("No receipt attached");
        return file;
    }

    // ---- categories ----

    @Transactional(readOnly = true)
    public List<Category> customCategories(Long userId) {
        return categories.findByUserIdOrderByName(userId);
    }

    @Transactional
    public Category createCategory(Long userId, TransactionRequests.NewCategory r) {
        List<String> builtIn = "income".equals(r.type()) ? Categories.INCOME : Categories.EXPENSE;
        if (builtIn.stream().anyMatch(r.name()::equalsIgnoreCase) || categories.existsByUserIdAndTypeAndNameIgnoreCase(userId, r.type(), r.name())) {
            throw ApiException.conflict("That category already exists");
        }
        Category c = new Category();
        c.setUserId(userId);
        c.setName(r.name());
        c.setType(r.type());
        return categories.save(c);
    }

    @Transactional
    public void deleteCategory(Long userId, Long id) {
        categories.delete(categories.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Category not found")));
    }
}
