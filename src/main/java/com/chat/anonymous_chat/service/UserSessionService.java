package com.chat.anonymous_chat.service;

import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {
    private final UserSessionRepository userSessionRepository;

    // in-memory cache for quick lookup
    private final Map<String, String> userIdToSessionId = new ConcurrentHashMap<>();
    private final Map<String, String> sessionIdToUserId = new ConcurrentHashMap<>();

    // adjective and noun list for generating funny display names
    private static final List<String> ADJECTIVES = Arrays.asList(
            "Silent", "Mystery", "Happy", "Sleepy", "Clever", "Swift", "Brave",
            "Calm", "Eager", "Gentle", "Jolly", "Kind", "Lively", "Proud", "Witty"
    );

    private static final List<String> NOUNS = Arrays.asList(
            "Panda", "Fox", "Tiger", "Bear", "Wolf", "Eagle", "Owl",
            "Dolphin", "Phoenix", "Dragon", "Lion", "Falcon", "Raven",
            "Hawk"
    );

    private static final String SHARE_CODE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ23456789";
    private static final int SHARE_CODE_LENGTH = 5;


    // create new anonymous
    @Transactional
    public UserIdentityDTO createAnonymousUser(){
        String userId = generateUserId();
        String displayName = generateDisplayName();
        String shareCode = generateUniqueShareCode();

        UserSession userSession = new UserSession();
        userSession.setUserId(userId);
        userSession.setDisplayName(displayName);
        userSession.setShareCode(shareCode);
        userSession.setOnline(false);
        userSession.setCreatedAt(LocalDateTime.now());
        userSession.setLastSeenAt(LocalDateTime.now());

        userSessionRepository.save(userSession);
        log.info("Created new anonymouse user: {} ({})", displayName, userId);

        return new UserIdentityDTO(
                userId, displayName, shareCode, userSession.getFullShareable(), true
        );
    }

    // get or create user session by websocket session id
    @Transactional
    public UserIdentityDTO getOrCreateUserSession(String websocketSessionId){
        // check if id exists
        String existingUserId = sessionIdToUserId.get(websocketSessionId);
        if(existingUserId != null){
            Optional<UserSession> existingUser = userSessionRepository.findByUserId(existingUserId);

            if(existingUser.isPresent()){
                UserSession user = existingUser.get();
                user.setOnline(true);
                user.setWebsocketSessionId(websocketSessionId);
                userSessionRepository.save(user);

                log.info("Reconnected existing user: {} ({})", user.getDisplayName(), user.getUserId());

                return new UserIdentityDTO(
                        user.getUserId(),
                        user.getDisplayName(),
                        user.getShareCode(),
                        user.getFullShareable(),
                        false
                );
            }
        }

        // create new user
        UserIdentityDTO newUser = createAnonymousUser();
        String userId = newUser.getUserId();

        // update maps
        userIdToSessionId.put(userId, websocketSessionId);
        userIdToSessionId.put(websocketSessionId, userId);

        // update user session with websocket session id
        Optional<UserSession> userSessionOpt = userSessionRepository.findByUserId(userId);
        if(userSessionOpt.isPresent()){
            UserSession userSession = userSessionOpt.get();
            userSession.setWebsocketSessionId(websocketSessionId);
            userSession.setOnline(true);
            userSessionRepository.save(userSession);
        }
        return newUser;
    }

    // find user by full shareable string
    @Transactional(readOnly = true)
    public Optional<UserSession> findUserByShareable(String shareable){
        if(shareable == null || !shareable.contains("#")){
            return Optional.empty();
        }
        String[] parts = shareable.split("#");
        if(parts.length != 2){
            return Optional.empty();
        }
        String displayName = parts[0];
        String shareCode = parts[1];

        return userSessionRepository.findByDisplayNameAndShareCode(displayName, shareCode);
    }

    // find user by share code only
    @Transactional(readOnly = true)
    public Optional<UserSession> findUserByShareCode(String shareCode){
        return userSessionRepository.findByShareCode(shareCode);
    }

    // update user's online status
    @Transactional
    public void updateOnlineStatus(String userId, boolean isOnline){
        Optional<UserSession> userOpt = userSessionRepository.findByUserId(userId);

        if(userOpt.isPresent()){
            UserSession user = userOpt.get();
            user.setOnline(isOnline);
            user.setLastSeenAt(LocalDateTime.now());
            userSessionRepository.save(user);

            log.info("Updated online status for user {}: {}", userId, isOnline);
        }
    }

    // In UserSessionService.java, add this method:
    public String getUserIdBySessionId(String websocketSessionId) {
        return sessionIdToUserId.get(websocketSessionId);
    }

    // get websocket session id for a user
    public String getWebSocketSessionId(String userId){
        return userIdToSessionId.get(userId);
    }

    // register websocket session
    public void registerSession(String websocketSessionId, String userId){
        userIdToSessionId.put(userId, websocketSessionId);
        sessionIdToUserId.put(websocketSessionId, userId);

        updateOnlineStatus(userId, true);
        log.info("Registered session {} for user {}", websocketSessionId, userId);
    }

    // remove websocket session
    @Transactional
    public void removeSession(String websocketSessionId){
        String userId = sessionIdToUserId.remove(websocketSessionId);
        if(userId != null){
            userIdToSessionId.remove(userId);
            updateOnlineStatus(userId, false);
            log.info("Removed session {} for user {}", websocketSessionId, userId);
        }
    }

    // check if a user is online
    public boolean isUserOnline(String userId){
        String sessionId = userIdToSessionId.get(userId);
        return sessionId != null;
    }

    // get all online users
    public List<UserSession> getOnlineUsers(){
        return userSessionRepository.findByIsOnlineTrue();
    }

    // clean up old sessions (run periodically)
    @Scheduled(fixedRate = 300000)
    @Transactional
    public void cleanupOldSessions(){
        LocalDateTime cutOffTime = LocalDateTime.now().minusHours(24);
        userSessionRepository.deleteOldSessions(cutOffTime);
        log.info("Cleaned up old user sessions");
    }

    // Private helper methods

    private String generateUserId() {
        return "user_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String generateDisplayName() {
        Random random = new Random();
        String adjective = ADJECTIVES.get(random.nextInt(ADJECTIVES.size()));
        String noun = NOUNS.get(random.nextInt(NOUNS.size()));
        int number = random.nextInt(100);
        return adjective + noun + number;
    }

    private String generateUniqueShareCode() {
        Random random = new Random();
        String shareCode;
        boolean isUnique;

        // Generate until we get a unique share code
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < SHARE_CODE_LENGTH; i++) {
                sb.append(SHARE_CODE_CHARS.charAt(random.nextInt(
                        SHARE_CODE_CHARS.length())));
            }
            shareCode = sb.toString();
            isUnique = userSessionRepository.findByShareCode(shareCode).isEmpty();
        } while (!isUnique);

        return shareCode;
    }

}
