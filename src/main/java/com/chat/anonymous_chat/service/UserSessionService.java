package com.chat.anonymous_chat.service;

import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {

    private final UserSessionRepository userSessionRepository;

    // In-memory mapping: websocketSessionId -> userId
    private final Map<String, String> sessionToUserMap = new ConcurrentHashMap<>();

    // In-memory mapping: userId -> websocketSessionId
    private final Map<String, String> userToSessionMap = new ConcurrentHashMap<>();

    /**
     * Create a new anonymous user (called from REST API)
     */
    @Transactional
    public UserIdentityDTO createAnonymousUser() {
        String userId = "user_" + UUID.randomUUID().toString().substring(0, 8);
        String displayName = generateDisplayName();
        String shareCode = generateShareCode();
        String fullShareable = displayName + "#" + shareCode;

        // Check if shareCode already exists (unlikely but possible)
        while (userSessionRepository.findByShareCode(shareCode).isPresent()) {
            shareCode = generateShareCode();
            fullShareable = displayName + "#" + shareCode;
        }

        UserSession userSession = new UserSession();
        userSession.setUserId(userId);
        userSession.setDisplayName(displayName);
        userSession.setShareCode(shareCode);
        userSession.setFullShareable(fullShareable);
        userSession.setOnline(false); // Not online yet, just registered

        userSessionRepository.save(userSession);

        log.info("Created new user: {} ({})", displayName, userId);

        return new UserIdentityDTO(userId, displayName, shareCode, fullShareable, true);
    }

    /**
     * Connect user to WebSocket (called when WebSocket connects)
     */
    @Transactional
    public UserIdentityDTO connectUser(String websocketSessionId, String userId) {
        log.info("Connecting user: userId={}, websocketSessionId={}", userId, websocketSessionId);

        // Find user in database
        Optional<UserSession> userOpt = userSessionRepository.findByUserId(userId);

        if (userOpt.isEmpty()) {
            log.error("User not found: {}", userId);
            throw new IllegalArgumentException("User not found: " + userId);
        }

        UserSession user = userOpt.get();

        // Update user status
        user.setWebsocketSessionId(websocketSessionId);
        user.setOnline(true);
        userSessionRepository.save(user);

        // Update in-memory mappings
        sessionToUserMap.put(websocketSessionId, userId);
        userToSessionMap.put(userId, websocketSessionId);

        log.info("User connected: {} ({}), session: {}", user.getDisplayName(), userId, websocketSessionId);

        return new UserIdentityDTO(
                user.getUserId(),
                user.getDisplayName(),
                user.getShareCode(),
                user.getFullShareable(),
                false
        );
    }

    /**
     * Disconnect user from WebSocket
     */
    @Transactional
    public void disconnectUser(String websocketSessionId) {
        String userId = sessionToUserMap.remove(websocketSessionId);

        if (userId != null) {
            userToSessionMap.remove(userId);

            // Update database
            userSessionRepository.findByUserId(userId).ifPresent(user -> {
                user.setOnline(false);
                user.setWebsocketSessionId(null);
                userSessionRepository.save(user);
                log.info("User disconnected: {} ({})", user.getDisplayName(), userId);
            });
        }
    }

    /**
     * Get userId from websocket session
     */
    public String getUserIdBySessionId(String websocketSessionId) {
        return sessionToUserMap.get(websocketSessionId);
    }

    /**
     * Get websocket session from userId
     */
    public String getSessionIdByUserId(String userId) {
        return userToSessionMap.get(userId);
    }

    /**
     * Check if user is online
     */
    public boolean isUserOnline(String userId) {
        return userToSessionMap.containsKey(userId);
    }

    /**
     * Find user by userId
     */
    public Optional<UserSession> findByUserId(String userId) {
        return userSessionRepository.findByUserId(userId);
    }

    /**
     * Find user by shareable code
     */
    public Optional<UserSession> findByShareable(String shareable) {
        return userSessionRepository.findByFullShareable(shareable);
    }

    // Helper methods for generating random names
    private String generateDisplayName() {
        String[] adjectives = {"Silent", "Mystery", "Happy", "Sleepy", "Clever", "Swift", "Brave"};
        String[] nouns = {"Panda", "Fox", "Tiger", "Bear", "Wolf", "Eagle", "Dragon"};
        Random random = new Random();

        String adjective = adjectives[random.nextInt(adjectives.length)];
        String noun = nouns[random.nextInt(nouns.length)];
        int number = random.nextInt(100);

        return adjective + noun + number;
    }

    private String generateShareCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ23456789";
        StringBuilder code = new StringBuilder();
        Random random = new Random();

        for (int i = 0; i < 5; i++) {
            code.append(chars.charAt(random.nextInt(chars.length())));
        }

        return code.toString();
    }
}