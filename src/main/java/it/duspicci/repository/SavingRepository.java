package it.duspicci.repository;

import it.duspicci.entity.SavingMovement;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import java.time.LocalDate;
import java.util.*;

public interface SavingRepository extends JpaRepository<SavingMovement, UUID> {
    @Query("select coalesce(sum(s.amountCents), 0) from SavingMovement s where s.userId = :userId")
    long total(UUID userId);
    @Query("select coalesce(sum(s.amountCents), 0) from SavingMovement s where s.userId = :userId and s.date >= :start and s.date < :end")
    long totalForMonth(UUID userId, LocalDate start, LocalDate end);
    Page<SavingMovement> findByUserId(UUID userId, Pageable pageable);
}
