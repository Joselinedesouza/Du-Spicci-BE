package it.duspicci.repository;

import it.duspicci.entity.Expense;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

import java.time.LocalDate;
import java.util.*;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    boolean existsByUserIdAndCategoryId(UUID userId, String categoryId);

    @Modifying(flushAutomatically = true)
    @Query(
            "update Expense e set e.categoryId = :newId, e.version = e.version + 1 where e.userId ="
                + " :userId and e.categoryId = :oldId")
    void moveCategory(UUID userId, String oldId, String newId);

    Optional<Expense> findByIdAndUserId(UUID id, UUID userId);

    Optional<Expense> findByRecurringExpenseIdAndRecurringMonth(UUID id, String month);

    List<Expense> findByUserIdAndDateGreaterThanEqualAndDateLessThan(
            UUID userId, LocalDate start, LocalDate end);

    @Query(
            "select e from Expense e where e.userId = :userId and e.date >= :start and e.date <"
                + " :end and (:category = '' or e.categoryId = :category) and lower(e.note) like"
                + " :pattern escape '!'")
    Page<Expense> search(
            UUID userId,
            LocalDate start,
            LocalDate end,
            String category,
            String pattern,
            Pageable pageable);
}
