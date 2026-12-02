package it.duspicci.repository;

import it.duspicci.entity.Category;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface CategoryRepository extends JpaRepository<Category, String> {
    List<Category> findByUserIdOrderByDisplayOrderAscIdAsc(UUID userId);

    Optional<Category> findByIdAndUserId(String id, UUID userId);

    boolean existsByIdAndUserId(String id, UUID userId);

    boolean existsByUserIdAndNormalizedNameAndIdNot(UUID userId, String normalizedName, String id);
}
