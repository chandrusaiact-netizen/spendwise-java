package com.spendwise.transaction;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Every query takes a userId, so one user's data can never be read through another user's login. */
public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    record GroupTotal(String name, BigDecimal total, Long count) {
    }

    record Entry(Instant at, String type, BigDecimal amount) {
    }

    Optional<Transaction> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    @Query("select new com.spendwise.transaction.TransactionRepository$GroupTotal(t.type, sum(t.amount), count(t)) "
            + "from Transaction t where t.userId = :userId and t.occurredAt >= :start and t.occurredAt < :end group by t.type")
    List<GroupTotal> totalsByType(Long userId, Instant start, Instant end);

    @Query("select new com.spendwise.transaction.TransactionRepository$GroupTotal(t.type, sum(t.amount), count(t)) "
            + "from Transaction t where t.userId = :userId group by t.type")
    List<GroupTotal> totalsByType(Long userId);

    @Query("select new com.spendwise.transaction.TransactionRepository$GroupTotal(t.category, sum(t.amount), count(t)) "
            + "from Transaction t where t.userId = :userId and t.type = :type and t.occurredAt >= :start and t.occurredAt < :end "
            + "group by t.category order by sum(t.amount) desc, t.category")
    List<GroupTotal> totalsByCategory(Long userId, String type, Instant start, Instant end);

    @Query("select new com.spendwise.transaction.TransactionRepository$Entry(t.occurredAt, t.type, t.amount) "
            + "from Transaction t where t.userId = :userId and t.occurredAt >= :start and t.occurredAt < :end")
    List<Entry> entries(Long userId, Instant start, Instant end);

    @Query("select t from Transaction t where t.userId = :userId and t.occurredAt >= :start and t.occurredAt < :end order by t.occurredAt desc, t.id desc")
    List<Transaction> recent(Long userId, Instant start, Instant end, Limit limit);

    @Query("select t from Transaction t where t.userId = :userId and t.type = 'expense' and t.occurredAt >= :start and t.occurredAt < :end order by t.amount desc, t.id desc")
    List<Transaction> largestExpenses(Long userId, Instant start, Instant end, Limit limit);

    @Query("select t from Transaction t where t.userId = :userId and t.occurredAt >= :start and t.occurredAt < :end order by t.occurredAt, t.id")
    List<Transaction> between(Long userId, Instant start, Instant end);

    /** Oldest first, so the latest choice wins when these are put in a map. */
    @Query("select t from Transaction t where t.userId = :userId and lower(t.title) in :titles order by t.id")
    List<Transaction> withTitles(Long userId, Collection<String> titles);

    @Query("select min(t.occurredAt) from Transaction t where t.userId = :userId")
    Instant firstDate(Long userId);

    @Query("select max(t.occurredAt) from Transaction t where t.userId = :userId")
    Instant lastDate(Long userId);
}
