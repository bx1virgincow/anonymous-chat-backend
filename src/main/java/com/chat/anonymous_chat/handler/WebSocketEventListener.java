package com.chat.anonymous_chat.handler;

import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebSocketEventListener {
    private final UserSessionService userSessionService;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event){
        SimpMessageHeaderAccessor header = SimpMessageHeaderAccessor.wrap(event.getMessage());
        String sessionId = header.getSessionId();

        log.info("Websocket connected: sessionId={}", sessionId);

        // create or retrieve user for this session
        var userIdentity = userSessionService.getOrCreateUserSession(sessionId);

        // store user info in the session attribute
        Map<String, Object> sessionAttributes = header.getSessionAttributes();

        if(sessionAttributes == null){
            sessionAttributes = new HashMap<>();
        }
        sessionAttributes.put("userId", userIdentity.getUserId());
        sessionAttributes.put("sessionId", sessionId);

        // send welcome message to user
        try{
            Map<String, Object> welcomeMessage = new HashMap<>();
            welcomeMessage.put("type", "WELCOME");
            welcomeMessage.put("userId", userIdentity.getUserId());
            welcomeMessage.put("displayName", userIdentity.getDisplayName());
            welcomeMessage.put("shareCode", userIdentity.getShareCode());
            welcomeMessage.put("fullShareable", userIdentity.getFullShareable());

            String destination = "/queue/user/" + userIdentity.getUserId();

            messagingTemplate.convertAndSend(destination, (Object) welcomeMessage);
        }catch (Exception e){
            log.error("Error sending welcome message", e);
        }
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event){
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.wrap(event.getMessage());
        String sessionId = headers.getSessionId();

        // remove user session
        userSessionService.removeSession(sessionId);

        log.info("Websocket disconnected: sessionId={}", sessionId);
    }
}
