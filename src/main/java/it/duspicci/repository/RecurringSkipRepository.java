package it.duspicci.repository;

import it.duspicci.entity.RecurringExpenseSkip;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RecurringSkipRepository extends JpaRepository<RecurringExpenseSkip, UUID> {
    boolean existsByRecurringExpenseIdAndMonth(UUID id, String month);
}
