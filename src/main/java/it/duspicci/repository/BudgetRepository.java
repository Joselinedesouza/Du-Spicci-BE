package it.duspicci.repository;

import it.duspicci.entity.MonthlyBudget;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface BudgetRepository extends JpaRepository<MonthlyBudget, UUID> {
    List<MonthlyBudget> findByUserId(UUID userId);

    Optional<MonthlyBudget> findByUserIdAndMonth(UUID userId, String month);
}
