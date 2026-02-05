package com.chat.anonymous_chat.repository;

import com.chat.anonymous_chat.model.entity.UserSession;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {
    Optional<UserSession> findByUserId(String userId);

    Optional<UserSession> findByShareCode(String shareCode);

    Optional<UserSession> findByWebsocketSessionId(String websocketSessionId);

    Optional<UserSession> findByFullShareable(String shareable);

    List<UserSession> findByDisplayNameContainingIgnoreCase(String displayName);

    // find users by share code
    Optional<UserSession> findByDisplayNameAndShareCode(String displayName, String sharedCode);

    // mark user as offline
    @Modifying
    @Transactional
    @Query("UPDATE UserSession u SET u.isOnline = false WHERE u.userId = :userId")
    void markOffline(String userId);

    // clean up old sessions
    @Modifying
    @Transactional
    @Query("DELETE FROM UserSession u WHERE u.lastSeenAt < :cutoffTime")
    void deleteOldSessions(LocalDateTime cutoffTime);
}
