package it.duspicci.repository;

import it.duspicci.entity.SharedEntry;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

import java.time.LocalDate;
import java.util.*;

public interface SharedEntryRepository extends JpaRepository<SharedEntry, UUID> {
    Page<SharedEntry> findByConnectionId(UUID connectionId, Pageable pageable);

    Optional<SharedEntry> findByIdAndConnectionId(UUID id, UUID connectionId);

    List<SharedEntry> findByConnectionIdOrderByDateAscCreatedAtAsc(UUID connectionId);

    @Query(
            "select e from SharedEntry e join UserConnection c on c.id = e.connectionId where"
                + " (c.firstUserId = :userId or c.secondUserId = :userId) and e.date >= :start and"
                + " e.date < :end")
    List<SharedEntry> forUserInMonth(UUID userId, LocalDate start, LocalDate end);
}
