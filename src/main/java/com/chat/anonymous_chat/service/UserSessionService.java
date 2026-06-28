package com.chat.anonymous_chat.service;

import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {

    private final UserSessionRepository userSessionRepository;

    /* =========================================================
       USER CREATION
       ========================================================= */

    @Transactional
    public UserIdentityDTO createAnonymousUser() {
        UserSession session = new UserSession();

        session.setUserId(UUID.randomUUID().toString());
        session.setDisplayName(generateDisplayName());
        session.setShareCode(generateShareCode());
        session.setOnline(false);

        UserSession saved = userSessionRepository.save(session);

        return toIdentityDTO(saved, true);
    }

    /* =========================================================
       CONNECT / DISCONNECT
       ========================================================= */

    @Transactional
    public UserIdentityDTO connectUser(String websocketSessionId, String userId) {
        UserSession session = userSessionRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("User not found"));

        session.setWebsocketSessionId(websocketSessionId);
        session.setOnline(true);
        session.setLastSeenAt(LocalDateTime.now());

        userSessionRepository.save(session);

        log.info("User {} connected with wsSession={}", userId, websocketSessionId);

        return toIdentityDTO(session);
    }

    @Transactional
    public void disconnectByWebsocketSession(String websocketSessionId) {
        Optional<UserSession> sessionOpt =
                userSessionRepository.findByWebsocketSessionId(websocketSessionId);

        if (sessionOpt.isEmpty()) return;

        UserSession session = sessionOpt.get();
        session.setOnline(false);
        session.setWebsocketSessionId(null);
        session.setLastSeenAt(LocalDateTime.now());

        userSessionRepository.save(session);

        log.info("User {} disconnected", session.getUserId());
    }

    /* =========================================================
       LOOKUPS
       ========================================================= */

    public Optional<UserSession> findByUserId(String userId) {
        return userSessionRepository.findByUserId(userId);
    }

    public Optional<UserSession> findByShareCode(String shareCode) {
        return userSessionRepository.findByShareCode(shareCode);
    }

    public Optional<UserSession> findByFullShareable(String fullShareable) {
        return userSessionRepository.findByFullShareable(fullShareable);
    }

    public String getUserIdBySessionId(String websocketSessionId) {
        return userSessionRepository
                .findByWebsocketSessionId(websocketSessionId)
                .map(UserSession::getUserId)
                .orElse(null);
    }

    public boolean isUserOnline(String userId) {
        return userSessionRepository.findByUserId(userId)
                .map(UserSession::isOnline)
                .orElse(false);
    }

    /* =========================================================
       CLEANUP
       ========================================================= */

    @Transactional
    public void cleanupInactiveSessions(LocalDateTime cutoff) {
        userSessionRepository.deleteOldSessions(cutoff);
    }

    /* =========================================================
       MAPPERS
       ========================================================= */

    private UserIdentityDTO toIdentityDTO(UserSession session) {
        return toIdentityDTO(session, false);
    }

    private UserIdentityDTO toIdentityDTO(UserSession session, boolean isNewUser) {
        return UserIdentityDTO.builder()
                .userId(session.getUserId())
                .displayName(session.getDisplayName())
                .shareCode(session.getShareCode())
                .fullShareable(session.getFullShareable())
                .isNewUser(isNewUser)
                .build();
    }

    /* =========================================================
       GENERATORS
       ========================================================= */

    private String generateDisplayName() {
        return "Anon" + (int) (Math.random() * 10_000);
    }

    private String generateShareCode() {
        return UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 5)
                .toUpperCase();
    }
}
