package com.chat.anonymous_chat.handler;

import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebSocketEventListener {

    private final UserSessionService userSessionService;

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();

        // Get userId from session attributes (set by WebSocketHandshakeInterceptor)
        String userId = null;

        // Try session attributes first (from HTTP handshake)
        Map<String, Object> sessionAttributes = headerAccessor.getSessionAttributes();
        if (sessionAttributes != null) {
            userId = (String) sessionAttributes.get("userId");
        }

        // If not found in session attributes, check STOMP CONNECT headers
        if (userId == null && headerAccessor.getNativeHeader("userId") != null) {
            userId = headerAccessor.getFirstNativeHeader("userId");
        }

        log.info("WebSocket CONNECTED: sessionId={}, userId={}", sessionId, userId);

        if (userId != null && !userId.isEmpty()) {
            try {
                userSessionService.connectUser(sessionId, userId);
                log.info("User session established: {} -> {}", userId, sessionId);
            } catch (Exception e) {
                log.error("Failed to connect user: {}", userId, e);
            }
        } else {
            log.warn("No userId found - client may need to send /app/user.connect message");
        }
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();

        log.info("WebSocket DISCONNECT: sessionId={}", sessionId);

        userSessionService.disconnectByWebsocketSession(sessionId);
    }
}