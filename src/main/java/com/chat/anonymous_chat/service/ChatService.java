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

    /**
     * Process incoming message
     */
    @Transactional
    public Map<String, Object> processMessage(String senderId, ChatMessageDTO chatMessage) {
        String receiverId = chatMessage.getReceiverId();
        String content = chatMessage.getContent();

        // Validate sender and receiver
        if (!userSessionService.isUserOnline(senderId)) {
            return createErrorResponse("Sender is not online");
        }

        if (!userSessionService.isUserOnline(receiverId)) {
            return createErrorResponse("Receiver is not online");
        }

        // Generate chat ID (sorted to ensure consistency)
        String chatId = generateChatId(senderId, receiverId);

        // Create and save message
        Message message = new Message();
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(content);
        message.setChatId(chatId);
        message.setExpiresAt(LocalDateTime.now().plusMinutes(1));
        message.setDelivered(true);

        Message savedMessage = messageRepository.save(message);

        // Get sender info
        Optional<UserSession> senderOpt = userSessionService.findUserByShareCode(
                userSessionService.getOrCreateUserSession(
                        userSessionService.getWebSocketSessionId(senderId)
                ).getShareCode()
        );

        String senderName = senderOpt.map(UserSession::getDisplayName).orElse("Unknown");

        // Prepare message for receiver
        Map<String, Object> messageForReceiver = new HashMap<>();
        messageForReceiver.put("type", "MESSAGE");
        messageForReceiver.put("messageId", savedMessage.getId().toString());
        messageForReceiver.put("senderId", senderId);
        messageForReceiver.put("senderName", senderName);
        messageForReceiver.put("content", content);
        messageForReceiver.put("chatId", chatId);
        messageForReceiver.put("timestamp", LocalDateTime.now().toString());
        messageForReceiver.put("expiresIn", 60L); // 60 seconds

        // Send to receiver
        String receiverSessionId = userSessionService.getWebSocketSessionId(receiverId);
        if (receiverSessionId != null) {
            messagingTemplate.convertAndSendToUser(
                    receiverSessionId,
                    "/queue/messages",
                    messageForReceiver
            );
            log.info("Message sent from {} to {}", senderId, receiverId);
        }

        // Prepare response for sender
        Map<String, Object> response = new HashMap<>();
        response.put("type", "MESSAGE_SENT");
        response.put("messageId", savedMessage.getId().toString());
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("delivered", true);

        return response;
    }

    /**
     * Start a new chat with another user
     */
    @Transactional
    public Map<String, Object> startChat(String userId, String targetShareable) {
        // Find target user
        Optional<UserSession> targetUserOpt = userSessionService.findUserByShareable(targetShareable);

        if (targetUserOpt.isEmpty()) {
            return createErrorResponse("User not found: " + targetShareable);
        }

        UserSession targetUser = targetUserOpt.get();

        // Check if target is online
        if (!userSessionService.isUserOnline(targetUser.getUserId())) {
            return createErrorResponse("User is offline: " + targetShareable);
        }

        // Get current user info
        Optional<UserSession> currentUserOpt = userSessionService.findUserByShareCode(
                userSessionService.getOrCreateUserSession(
                        userSessionService.getWebSocketSessionId(userId)
                ).getShareCode()
        );

        if (currentUserOpt.isEmpty()) {
            return createErrorResponse("Your user session is invalid");
        }

        UserSession currentUser = currentUserOpt.get();

        // Generate chat ID
        String chatId = generateChatId(userId, targetUser.getUserId());

        // Notify both users
        Map<String, Object> notificationToTarget = new HashMap<>();
        notificationToTarget.put("type", "CHAT_REQUEST");
        notificationToTarget.put("chatId", chatId);
        notificationToTarget.put("fromUserId", userId);
        notificationToTarget.put("fromUserName", currentUser.getDisplayName());
        notificationToTarget.put("fromShareable", currentUser.getFullShareable());
        notificationToTarget.put("timestamp", LocalDateTime.now().toString());

        // Send notification to target user
        String targetSessionId = userSessionService.getWebSocketSessionId(targetUser.getUserId());
        if (targetSessionId != null) {
            messagingTemplate.convertAndSendToUser(
                    targetSessionId,
                    "/queue/chats",
                    notificationToTarget
            );
        }

        // Prepare response for current user
        Map<String, Object> response = new HashMap<>();
        response.put("type", "CHAT_STARTED");
        response.put("chatId", chatId);
        response.put("withUserId", targetUser.getUserId());
        response.put("withUserName", targetUser.getDisplayName());
        response.put("withShareable", targetUser.getFullShareable());
        response.put("timestamp", LocalDateTime.now().toString());

        log.info("Chat started between {} and {}",
                currentUser.getDisplayName(), targetUser.getDisplayName());

        return response;
    }

    /**
     * Send typing indicator
     */
    public void sendTypingIndicator(String userId, String chatId, boolean isTyping) {
        // Extract other user's ID from chatId
        String otherUserId = extractOtherUserId(chatId, userId);

        if (otherUserId == null) {
            log.warn("Invalid chatId for typing indicator: {}", chatId);
            return;
        }

        // Send typing indicator to other user
        String otherUserSessionId = userSessionService.getWebSocketSessionId(otherUserId);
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

    /**
     * Send read receipt
     */
    @Transactional
    public void sendReadReceipt(String userId, String messageId) {
        try {
            UUID msgId = UUID.fromString(messageId);
            Optional<Message> messageOpt = messageRepository.findById(msgId);

            if (messageOpt.isPresent()) {
                Message message = messageOpt.get();

                // Verify this user is the receiver
                if (message.getReceiverId().equals(userId)) {
//                    message.setRead(true);
                    messageRepository.save(message);

                    // Notify sender that message was read
                    String senderSessionId = userSessionService.getWebSocketSessionId(message.getSenderId());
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
        } catch (IllegalArgumentException e) {
            log.error("Invalid message ID: {}", messageId, e);
        }
    }

    /**
     * Clean up expired messages (runs every minute)
     */
    @Scheduled(fixedRate = 60000) // Every minute
    @Transactional
    public void cleanupExpiredMessages() {
        LocalDateTime now = LocalDateTime.now();
        messageRepository.deleteExpiredMessages(now);
        log.debug("Cleaned up expired messages");
    }

    // Helper methods

    private Map<String, Object> createErrorResponse(String error) {
        Map<String, Object> response = new HashMap<>();
        response.put("type", "ERROR");
        response.put("message", error);
        response.put("timestamp", LocalDateTime.now().toString());
        return response;
    }

    private String generateChatId(String user1, String user2) {
        // Sort IDs to ensure consistent chat ID regardless of who initiates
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