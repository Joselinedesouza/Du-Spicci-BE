package it.duspicci.repository;

import it.duspicci.entity.PasswordResetToken;

import org.springframework.data.jpa.repository.*;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetRepository extends JpaRepository<PasswordResetToken, UUID> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    interface CurrentToken {
        String getTokenHash();

        Instant getExpiresAt();
    }

    @Query(
            "select t.tokenHash as tokenHash, t.expiresAt as expiresAt from PasswordResetToken t"
                + " where t.userId = :userId")
    CurrentToken findCurrentToken(UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("update PasswordResetToken t set t.tokenHash = null where t.userId = :userId")
    void consume(UUID userId);
}
