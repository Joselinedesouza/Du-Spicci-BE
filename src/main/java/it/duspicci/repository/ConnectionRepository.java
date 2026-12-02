package it.duspicci.repository;

import it.duspicci.entity.UserConnection;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface ConnectionRepository extends JpaRepository<UserConnection, UUID> {
    List<UserConnection> findByFirstUserIdOrSecondUserIdOrderByCreatedAtDesc(
            UUID firstUserId, UUID secondUserId);

    Optional<UserConnection> findByFirstUserIdAndSecondUserId(UUID firstUserId, UUID secondUserId);

    long countByInvitedByAndStatus(UUID invitedBy, UserConnection.Status status);
}
