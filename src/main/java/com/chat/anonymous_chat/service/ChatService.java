package com.chat.anonymous_chat.service;

import com.chat.anonymous_chat.model.ChatMessageDTO;
import com.chat.anonymous_chat.model.entity.Message;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final MessageRepository messageRepository;
    private final UserSessionService userSessionService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public Map<String, Object> processMessage(String senderId, ChatMessageDTO chatMessage) {
        String receiverId = chatMessage.getReceiverId();
        String content = chatMessage.getContent();

        log.info("processMessage: from={}, to={}", senderId, receiverId);

        // Validate users exist
        if (userSessionService.findByUserId(senderId).isEmpty()) {
            return createErrorResponse("Sender not found");
        }

        Optional<UserSession> receiverOpt = userSessionService.findByUserId(receiverId);
        if (receiverOpt.isEmpty()) {
            return createErrorResponse("Receiver not found");
        }

        // Generate chat ID
        String chatId = generateChatId(senderId, receiverId);

        // Create and save message
        Message message = new Message();
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(content);
        message.setChatId(chatId);
        message.setExpiresAt(LocalDateTime.now().plusSeconds(60));
        message.setDelivered(true);

        Message savedMessage = messageRepository.save(message);

        // Get sender info
        Optional<UserSession> senderOpt = userSessionService.findByUserId(senderId);
        String senderName = senderOpt.map(UserSession::getDisplayName).orElse("Unknown");

        // Send to receiver if online
        if (userSessionService.isUserOnline(receiverId)) {
            String receiverSessionId = userSessionService.getSessionIdByUserId(receiverId);

            if (receiverSessionId != null) {
                Map<String, Object> messageForReceiver = new HashMap<>();
                messageForReceiver.put("type", "MESSAGE");
                messageForReceiver.put("messageId", savedMessage.getId().toString());
                messageForReceiver.put("senderId", senderId);
                messageForReceiver.put("senderName", senderName);
                messageForReceiver.put("receiverId", receiverId);
                messageForReceiver.put("content", content);
                messageForReceiver.put("chatId", chatId);
                messageForReceiver.put("timestamp", LocalDateTime.now().toString());
                messageForReceiver.put("expiresIn", 60L);

                messagingTemplate.convertAndSendToUser(
                        receiverSessionId,
                        "/queue/messages",
                        messageForReceiver
                );

                log.info("Message sent to receiver: {}", receiverId);
            }
        } else {
            log.warn("Receiver offline: {}", receiverId);
        }

        // Response for sender
        Map<String, Object> response = new HashMap<>();
        response.put("type", "MESSAGE_SENT");
        response.put("messageId", savedMessage.getId().toString());
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("delivered", userSessionService.isUserOnline(receiverId));

        return response;
    }

    @Transactional
    public Map<String, Object> startChat(String userId, String targetShareable) {
        log.info("startChat: user={}, target={}", userId, targetShareable);

        // Find target user
        Optional<UserSession> targetUserOpt = userSessionService.findByShareable(targetShareable);

        if (targetUserOpt.isEmpty()) {
            return createErrorResponse("User not found: " + targetShareable);
        }

        UserSession targetUser = targetUserOpt.get();

        // Check if target is online
        if (!userSessionService.isUserOnline(targetUser.getUserId())) {
            return createErrorResponse("User is offline: " + targetShareable);
        }

        // Get current user info
        Optional<UserSession> currentUserOpt = userSessionService.findByUserId(userId);

        if (currentUserOpt.isEmpty()) {
            return createErrorResponse("Your user session is invalid");
        }

        UserSession currentUser = currentUserOpt.get();

        // Generate chat ID
        String chatId = generateChatId(userId, targetUser.getUserId());

        // Notify target user
        String targetSessionId = userSessionService.getSessionIdByUserId(targetUser.getUserId());

        if (targetSessionId != null) {
            Map<String, Object> notificationToTarget = new HashMap<>();
            notificationToTarget.put("type", "CHAT_REQUEST");
            notificationToTarget.put("chatId", chatId);
            notificationToTarget.put("fromUserId", userId);
            notificationToTarget.put("fromUserName", currentUser.getDisplayName());
            notificationToTarget.put("fromShareable", currentUser.getFullShareable());
            notificationToTarget.put("timestamp", LocalDateTime.now().toString());

            messagingTemplate.convertAndSendToUser(
                    targetSessionId,
                    "/queue/chats",
                    notificationToTarget
            );
        }

        // Response for current user
        Map<String, Object> response = new HashMap<>();
        response.put("type", "CHAT_STARTED");
        response.put("chatId", chatId);
        response.put("withUserId", targetUser.getUserId());
        response.put("withUserName", targetUser.getDisplayName());
        response.put("withShareable", targetUser.getFullShareable());
        response.put("timestamp", LocalDateTime.now().toString());

        log.info("Chat started: {} <-> {}", currentUser.getDisplayName(), targetUser.getDisplayName());

        return response;
    }

    public void sendTypingIndicator(String userId, String chatId, boolean isTyping) {
        String otherUserId = extractOtherUserId(chatId, userId);

        if (otherUserId == null) {
            log.warn("Invalid chatId for typing indicator: {}", chatId);
            return;
        }

        if (userSessionService.isUserOnline(otherUserId)) {
            String otherUserSessionId = userSessionService.getSessionIdByUserId(otherUserId);

            if (otherUserSessionId != null) {
                Map<String, Object> typingMessage = new HashMap<>();
                typingMessage.put("type", "TYPING");
                typingMessage.put("chatId", chatId);
                typingMessage.put("isTyping", isTyping);

                messagingTemplate.convertAndSendToUser(
                        otherUserSessionId,
                        "/queue/typing",
                        typingMessage
                );
            }
        }
    }

    @Transactional
    public void sendReadReceipt(String userId, String messageId) {
        try {
            UUID msgId = UUID.fromString(messageId);
            Optional<Message> messageOpt = messageRepository.findById(msgId);

            if (messageOpt.isPresent()) {
                Message message = messageOpt.get();

                if (message.getReceiverId().equals(userId)) {
                    messageRepository.save(message);

                    if (userSessionService.isUserOnline(message.getSenderId())) {
                        String senderSessionId = userSessionService.getSessionIdByUserId(message.getSenderId());

                        if (senderSessionId != null) {
                            Map<String, Object> readReceipt = new HashMap<>();
                            readReceipt.put("type", "READ_RECEIPT");
                            readReceipt.put("messageId", messageId);

                            messagingTemplate.convertAndSendToUser(
                                    senderSessionId,
                                    "/queue/receipts",
                                    readReceipt
                            );
                        }
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            log.error("Invalid message ID: {}", messageId, e);
        }
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void cleanupExpiredMessages() {
        LocalDateTime now = LocalDateTime.now();
        messageRepository.deleteExpiredMessages(now);
        log.debug("Cleaned up expired messages");
    }

    private Map<String, Object> createErrorResponse(String error) {
        Map<String, Object> response = new HashMap<>();
        response.put("type", "ERROR");
        response.put("message", error);
        response.put("timestamp", LocalDateTime.now().toString());
        return response;
    }

    private String generateChatId(String user1, String user2) {
        if (user1.compareTo(user2) < 0) {
            return user1 + "_" + user2;
        } else {
            return user2 + "_" + user1;
        }
    }

    private String extractOtherUserId(String chatId, String currentUserId) {
        if (!chatId.contains("_")) {
            return null;
        }

        String[] parts = chatId.split("_");
        if (parts.length != 2) {
            return null;
        }

        if (parts[0].equals(currentUserId)) {
            return parts[1];
        } else if (parts[1].equals(currentUserId)) {
            return parts[0];
        }

        return null;
    }
}