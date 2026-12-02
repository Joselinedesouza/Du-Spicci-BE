package it.duspicci.repository;

import it.duspicci.entity.AppUser;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface UserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByNickname(String nickname);

    boolean existsByNicknameAndIdNot(String nickname, UUID id);

    boolean existsByEmail(String email);

    @Query("select u.credentialsVersion from AppUser u where u.id = :id")
    Optional<Long> findCredentialsVersion(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> findForUpdate(UUID id);
}
