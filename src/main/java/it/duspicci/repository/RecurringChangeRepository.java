package it.duspicci.repository;

import it.duspicci.entity.RecurringExpenseChange;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface RecurringChangeRepository extends JpaRepository<RecurringExpenseChange, UUID> {
    @Query(
            "select (count(c) > 0) from RecurringExpenseChange c where c.categoryId = :categoryId"
                + " and c.recurringExpenseId in (select r.id from RecurringExpense r where r.userId"
                + " = :userId)")
    boolean hasCategory(UUID userId, String categoryId);

    @Modifying(flushAutomatically = true)
    @Query(
            "update RecurringExpenseChange c set c.categoryId = :newId where c.categoryId = :oldId"
                + " and c.recurringExpenseId in (select r.id from RecurringExpense r where r.userId"
                + " = :userId)")
    void moveCategory(UUID userId, String oldId, String newId);

    Optional<RecurringExpenseChange>
            findFirstByRecurringExpenseIdAndStartMonthLessThanEqualOrderByStartMonthDesc(
                    UUID id, String month);

    Optional<RecurringExpenseChange> findByRecurringExpenseIdAndStartMonth(UUID id, String month);

    void deleteByRecurringExpenseIdAndStartMonthGreaterThan(UUID id, String month);
}
