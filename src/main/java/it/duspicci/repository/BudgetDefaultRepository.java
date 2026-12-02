package it.duspicci.repository;

import it.duspicci.entity.BudgetDefault;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface BudgetDefaultRepository extends JpaRepository<BudgetDefault, UUID> {
    List<BudgetDefault> findByUserId(UUID userId);

    Optional<BudgetDefault> findFirstByUserIdAndStartMonthLessThanEqualOrderByStartMonthDesc(
            UUID userId, String month);

    Optional<BudgetDefault> findByUserIdAndStartMonth(UUID userId, String month);

    void deleteByUserIdAndStartMonthGreaterThan(UUID userId, String month);
}
