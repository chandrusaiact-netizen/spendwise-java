package com.spendwise.budget;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Long> {
    List<Budget> findByUserIdAndBudgetMonthAndBudgetYearOrderByCategory(Long userId, int month, int year);

    Optional<Budget> findByUserIdAndCategoryAndBudgetMonthAndBudgetYear(Long userId, String category, int month, int year);

    Optional<Budget> findByIdAndUserId(Long id, Long userId);
}
