package com.chat.anonymous_chat.controllers;

import com.chat.anonymous_chat.model.ChatMessageDTO;
import com.chat.anonymous_chat.model.ChatRequestDTO;
import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.service.ChatService;
import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequiredArgsConstructor
@Slf4j
public class ChatController {

    private final ChatService chatService;
    private final UserSessionService userSessionService;

    /**
     * Send a message
     * Destination: /app/chat.send
     */
    @MessageMapping("/chat.send")
    @SendToUser("/queue/messages")
    public Map<String, Object> sendMessage(
            @Payload ChatMessageDTO chatMessage,
            SimpMessageHeaderAccessor headerAccessor
    ) {
        String sessionId = headerAccessor.getSessionId();
        String senderId = userSessionService.getUserIdBySessionId(sessionId);

        log.info("sendMessage: sessionId={}, senderId={}", sessionId, senderId);

        if (senderId == null) {
            return createErrorResponse("Session not found. Please reconnect.");
        }

        return chatService.processMessage(senderId, chatMessage);
    }

    /**
     * Start a chat
     * Destination: /app/chat.start
     */
    @MessageMapping("/chat.start")
    @SendToUser("/queue/chats")
    public Map<String, Object> startChat(
            @Payload ChatRequestDTO request,
            SimpMessageHeaderAccessor headerAccessor
    ) {
        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        log.info("startChat: sessionId={}, userId={}, target={}",
                sessionId, userId, request.getTargetShareCode());

        if (userId == null) {
            return createErrorResponse("Session not found. Please reconnect.");
        }

        return chatService.startChat(userId, request.getTargetShareCode());
    }

    /**
     * Send typing indicator
     * Destination: /app/chat.typing
     */
    @MessageMapping("/chat.typing")
    public void sendTypingIndicator(
            @Payload Map<String, Object> payload,
            SimpMessageHeaderAccessor headerAccessor
    ) {
        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        if (userId != null) {
            String chatId = (String) payload.get("chatId");
            Boolean isTyping = (Boolean) payload.get("isTyping");

            chatService.sendTypingIndicator(userId, chatId, isTyping != null && isTyping);
        }
    }

    /**
     * Send read receipt
     * Destination: /app/chat.read
     */
    @MessageMapping("/chat.read")
    public void sendReadReceipt(
            @Payload Map<String, String> payload,
            SimpMessageHeaderAccessor headerAccessor
    ) {
        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        if (userId != null) {
            String messageId = payload.get("messageId");
            chatService.sendReadReceipt(userId, messageId);
        }
    }

    /**
     * Connect user session
     * Destination: /app/user.connect
     * This MUST be called after WebSocket connects to establish session mapping
     */
    @MessageMapping("/user.connect")
    @SendToUser("/queue/connection")
    public Map<String, Object> connectUserSession(
            @Payload Map<String, String> payload,
            SimpMessageHeaderAccessor headerAccessor
    ) {
        String sessionId = headerAccessor.getSessionId();
        String userId = payload.get("userId");

        log.info("connectUserSession: sessionId={}, userId={}", sessionId, userId);

        Map<String, Object> response = new HashMap<>();

        if (userId == null || userId.isEmpty()) {
            response.put("type", "ERROR");
            response.put("message", "userId is required");
            return response;
        }

        try {
            // Connect the user
            UserIdentityDTO userIdentity = userSessionService.connectUser(sessionId, userId);

            response.put("type", "CONNECTED");
            response.put("userId", userIdentity.getUserId());
            response.put("displayName", userIdentity.getDisplayName());
            response.put("shareCode", userIdentity.getShareCode());
            response.put("fullShareable", userIdentity.getFullShareable());
            response.put("sessionId", sessionId);

            log.info("User session connected: {} -> {}", userId, sessionId);

            return response;
        } catch (Exception e) {
            log.error("Failed to connect user session", e);
            response.put("type", "ERROR");
            response.put("message", "Failed to connect: " + e.getMessage());
            return response;
        }
    }

    private Map<String, Object> createErrorResponse(String error) {
        Map<String, Object> response = new HashMap<>();
        response.put("type", "ERROR");
        response.put("message", error);
        return response;
    }
}