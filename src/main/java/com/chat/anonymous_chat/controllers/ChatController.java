package com.chat.anonymous_chat.controllers;

import com.chat.anonymous_chat.model.*;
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
     * Handle incoming chat messages
     * Destination: /app/chat.send
     */
    @MessageMapping("/chat.send")
    @SendToUser("/queue/messages")
    public Map<String, Object> sendMessage(
            @Payload ChatMessageDTO chatMessage,
            SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        log.info("Received message from {}: {}", userId, chatMessage.getContent());

        // Process the message
        return chatService.processMessage(userId, chatMessage);
    }

    /**
     * Start a new chat with another user
     * Destination: /app/chat.start
     */
    @MessageMapping("/chat.start")
    @SendToUser("/queue/chats")
    public Map<String, Object> startChat(
            @Payload ChatRequestDTO chatRequest,
            SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        log.info("User {} wants to start chat with: {}", userId, chatRequest.getTargetShareCode());

        // Start chat with target user
        return chatService.startChat(userId, chatRequest.getTargetShareCode());
    }

    /**
     * Handle typing indicators
     * Destination: /app/chat.typing
     */
    @MessageMapping("/chat.typing")
    public void sendTypingIndicator(
            @Payload Map<String, Object> typingData,
            SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);
        String chatId = (String) typingData.get("chatId");
        boolean isTyping = (Boolean) typingData.get("isTyping");

        chatService.sendTypingIndicator(userId, chatId, isTyping);
    }

    /**
     * Handle read receipts
     * Destination: /app/chat.read
     */
    @MessageMapping("/chat.read")
    public void sendReadReceipt(
            @Payload Map<String, Object> readData,
            SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);
        String messageId = (String) readData.get("messageId");

        chatService.sendReadReceipt(userId, messageId);
    }

    /**
     * Get user info
     * Destination: /app/user.info
     */
    @MessageMapping("/user.info")
    @SendToUser("/queue/info")
    public Map<String, Object> getUserInfo(SimpMessageHeaderAccessor headerAccessor) {
        String sessionId = headerAccessor.getSessionId();
        var userIdentity = userSessionService.getOrCreateUserSession(sessionId);

        Map<String, Object> response = new HashMap<>();
        response.put("type", "USER_INFO");
        response.put("userId", userIdentity.getUserId());
        response.put("displayName", userIdentity.getDisplayName());
        response.put("shareCode", userIdentity.getShareCode());
        response.put("fullShareable", userIdentity.getFullShareable());
        response.put("isNewUser", userIdentity.isNewUser());

        return response;
    }
}