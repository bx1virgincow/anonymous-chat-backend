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
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
@RequiredArgsConstructor
@Slf4j
public class ChatController {

    private final ChatService chatService;
    private final UserSessionService userSessionService;
    private final SimpMessagingTemplate messagingTemplate;

    /* =========================================================
       SEND MESSAGE
       ========================================================= */

    @MessageMapping("/chat.send")
    public void sendMessage(
            @Payload ChatMessageDTO message,
            SimpMessageHeaderAccessor headers
    ) {
        String sessionId = headers.getSessionId();
        String senderId = userSessionService.getUserIdBySessionId(sessionId);

        if (senderId == null) {
            sendError(sessionId, "/queue/messages", "Session not found");
            return;
        }

        Map<String, Object> result =
                chatService.processMessage(senderId, message);

        // Always echo back to sender (by userId)
        messagingTemplate.convertAndSendToUser(
                senderId,
                "/queue/messages",
                result
        );
    }

    /* =========================================================
       START CHAT
       ========================================================= */

    @MessageMapping("/chat.start")
    public void startChat(
            @Payload ChatRequestDTO request,
            SimpMessageHeaderAccessor headers
    ) {
        String sessionId = headers.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        if (userId == null) {
            sendError(sessionId, "/queue/chats", "Session not found");
            return;
        }

        Map<String, Object> response =
                chatService.startChat(userId, request.getTargetShareCode());

        messagingTemplate.convertAndSendToUser(
                userId,
                "/queue/chats",
                response
        );
    }

    /* =========================================================
       TYPING INDICATOR
       ========================================================= */

    @MessageMapping("/chat.typing")
    public void typing(
            @Payload Map<String, Object> payload,
            SimpMessageHeaderAccessor headers
    ) {
        String sessionId = headers.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        if (userId == null) return;

        String chatId = (String) payload.get("chatId");
        Boolean isTyping = (Boolean) payload.get("isTyping");

        chatService.sendTypingIndicator(
                userId,
                chatId,
                isTyping != null && isTyping
        );
    }

    /* =========================================================
       READ RECEIPT
       ========================================================= */

    @MessageMapping("/chat.read")
    public void read(
            @Payload Map<String, String> payload,
            SimpMessageHeaderAccessor headers
    ) {
        String sessionId = headers.getSessionId();
        String userId = userSessionService.getUserIdBySessionId(sessionId);

        if (userId == null) return;

        chatService.sendReadReceipt(
                userId,
                payload.get("messageId")
        );
    }

    /* =========================================================
       CONNECT USER
       ========================================================= */

    @MessageMapping("/user.connect")
    public void connect(
            @Payload Map<String, String> payload,
            SimpMessageHeaderAccessor headers
    ) {
        String sessionId = headers.getSessionId();
        String userId = payload.get("userId");

        if (userId == null || userId.isBlank()) {
            sendError(sessionId, "/queue/connection", "userId is required");
            return;
        }

        try {
            UserIdentityDTO identity =
                    userSessionService.connectUser(sessionId, userId);

            messagingTemplate.convertAndSendToUser(
                    userId,
                    "/queue/connection",
                    Map.of(
                            "type", "CONNECTED",
                            "userId", identity.getUserId(),
                            "displayName", identity.getDisplayName(),
                            "shareCode", identity.getShareCode(),
                            "fullShareable", identity.getFullShareable()
                    )
            );

            // Push any messages that arrived while the user was offline
            chatService.deliverPendingMessages(userId);

        } catch (Exception e) {
            sendError(sessionId, "/queue/connection", e.getMessage());
        }
    }

    /* =========================================================
       HELPERS
       ========================================================= */

    private void sendError(String sessionId, String destination, String message) {
        messagingTemplate.convertAndSendToUser(
                sessionId,
                destination,
                Map.of(
                        "type", "ERROR",
                        "message", message
                )
        );
    }
}
