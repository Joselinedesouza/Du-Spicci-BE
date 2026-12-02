package it.duspicci.repository;

import it.duspicci.entity.RecurringExpense;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, UUID> {
    @Modifying(flushAutomatically = true)
    @Query(
            "update RecurringExpense r set r.version = r.version + 1, r.updatedAt = :updatedAt"
                + " where r.userId = :userId and r.id in (select c.recurringExpenseId from"
                + " RecurringExpenseChange c where c.categoryId = :categoryId)")
    void markCategoryChanged(UUID userId, String categoryId, java.time.Instant updatedAt);

    List<RecurringExpense> findByUserId(UUID userId);

    Optional<RecurringExpense> findByIdAndUserId(UUID id, UUID userId);
}
