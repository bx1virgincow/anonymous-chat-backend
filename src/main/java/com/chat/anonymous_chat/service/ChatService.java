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
import java.util.List;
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

    /* =========================================================
       MESSAGE SENDING
       ========================================================= */

    @Transactional
    public Map<String, Object> processMessage(String senderId, ChatMessageDTO chatMessage) {

        String receiverId = chatMessage.getReceiverId();
        String content = chatMessage.getContent();
        String clientMessageId = chatMessage.getMessageId();

        log.info(
                "processMessage: from={}, to={}, contentLength={}, clientMsgId={}",
                senderId, receiverId, content.length(), clientMessageId
        );

        Optional<UserSession> senderOpt = userSessionService.findByUserId(senderId);
        Optional<UserSession> receiverOpt = userSessionService.findByUserId(receiverId);

        if (senderOpt.isEmpty()) {
            log.error("Sender not found: {}", senderId);
            return error("Sender not found");
        }

        if (receiverOpt.isEmpty()) {
            log.error("Receiver not found: {}", receiverId);
            return error("Receiver not found");
        }

        String chatId = generateChatId(senderId, receiverId);

        Message message = new Message();

        if (clientMessageId != null && !clientMessageId.isBlank()) {
            try {
                message.setId(UUID.fromString(clientMessageId));
            } catch (IllegalArgumentException e) {
                log.warn("Invalid client messageId: {}", clientMessageId);
            }
        }

        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setChatId(chatId);
        message.setContent(content);
        message.setExpiresAt(LocalDateTime.now().plusDays(7));
        message.setDelivered(false);

        Message saved = messageRepository.saveAndFlush(message);

        log.info("✓ Message persisted: {}", saved.getId());

        boolean delivered = false;

        if (userSessionService.isUserOnline(receiverId)) {

            Map<String, Object> payload = new HashMap<>();
            payload.put("type", "MESSAGE");
            payload.put("messageId", saved.getId().toString());
            payload.put("chatId", chatId);
            payload.put("senderId", senderId);
            payload.put("senderName", senderOpt.get().getDisplayName());
            payload.put("senderShareable", senderOpt.get().getFullShareable());
            payload.put("receiverId", receiverId);
            payload.put("content", content);
            payload.put("timestamp", saved.getCreatedAt().toString());

            try {
                messagingTemplate.convertAndSendToUser(
                        receiverId,                 // ✅ USER ID (Principal)
                        "/queue/messages",
                        payload
                );
                delivered = true;
                log.info("✓ Message routed to userId={}", receiverId);
            } catch (Exception e) {
                log.error("✗ Failed to route message to {}", receiverId, e);
            }
        } else {
            log.info("Receiver offline: {}", receiverId);
        }

        saved.setDelivered(delivered);
        messageRepository.save(saved);

        Map<String, Object> response = new HashMap<>();
        response.put("type", "MESSAGE_SENT");
        response.put("messageId", saved.getId().toString());
        response.put("chatId", chatId);
        response.put("timestamp", saved.getCreatedAt().toString());
        response.put("delivered", delivered);

        log.info(
                "✓ Message complete: id={}, delivered={}",
                saved.getId(), delivered
        );

        return response;
    }

    /* =========================================================
       CHAT START
       ========================================================= */

    @Transactional
    public Map<String, Object> startChat(String userId, String targetShareable) {

        Optional<UserSession> targetOpt = targetShareable.contains("#")
                ? userSessionService.findByFullShareable(targetShareable)
                : userSessionService.findByShareCode(targetShareable);

        if (targetOpt.isEmpty()) {
            return error("User not found");
        }

        UserSession target = targetOpt.get();

        if (!userSessionService.isUserOnline(target.getUserId())) {
            return error("User is offline");
        }

        UserSession current =
                userSessionService.findByUserId(userId)
                        .orElseThrow(() -> new IllegalStateException("Invalid session"));

        String chatId = generateChatId(userId, target.getUserId());

        Map<String, Object> notification = new HashMap<>();
        notification.put("type", "CHAT_REQUEST");
        notification.put("chatId", chatId);
        notification.put("fromUserId", userId);
        notification.put("fromUserName", current.getDisplayName());
        notification.put("fromShareable", current.getFullShareable());
        notification.put("timestamp", LocalDateTime.now().toString());

        messagingTemplate.convertAndSendToUser(
                target.getUserId(),             // ✅ USER ID
                "/queue/chats",
                notification
        );

        Map<String, Object> response = new HashMap<>();
        response.put("type", "CHAT_STARTED");
        response.put("chatId", chatId);
        response.put("withUserId", target.getUserId());
        response.put("withUserName", target.getDisplayName());
        response.put("withShareable", target.getFullShareable());
        response.put("timestamp", LocalDateTime.now().toString());

        return response;
    }

    /* =========================================================
       TYPING INDICATOR
       ========================================================= */

    public void sendTypingIndicator(String userId, String chatId, boolean isTyping) {

        String otherUserId = extractOtherUserId(chatId, userId);
        if (otherUserId == null) return;

        if (!userSessionService.isUserOnline(otherUserId)) return;

        Map<String, Object> payload = new HashMap<>();
        payload.put("type", "TYPING");
        payload.put("chatId", chatId);
        payload.put("isTyping", isTyping);

        messagingTemplate.convertAndSendToUser(
                otherUserId,                    // ✅ USER ID
                "/queue/typing",
                payload
        );
    }

    /* =========================================================
       READ RECEIPTS
       ========================================================= */

    @Transactional
    public void sendReadReceipt(String userId, String messageId) {

        UUID id;
        try {
            id = UUID.fromString(messageId);
        } catch (IllegalArgumentException e) {
            log.error("Invalid messageId: {}", messageId);
            return;
        }

        Optional<Message> msgOpt = messageRepository.findById(id);
        if (msgOpt.isEmpty()) return;

        Message msg = msgOpt.get();

        if (!userId.equals(msg.getReceiverId())) return;

        String chatId = msg.getChatId();
        String senderId = msg.getSenderId();

        // Notify sender of read receipt before deleting
        if (userSessionService.isUserOnline(senderId)) {
            Map<String, Object> receipt = new HashMap<>();
            receipt.put("type", "READ_RECEIPT");
            receipt.put("messageId", messageId);
            receipt.put("chatId", chatId);

            messagingTemplate.convertAndSendToUser(
                    senderId,
                    "/queue/receipts",
                    receipt
            );
        }

        // Delete the message — it has been read
        messageRepository.deleteById(id);

        // Tell both parties to remove the message from their UI
        Map<String, Object> deleted = new HashMap<>();
        deleted.put("type", "MESSAGE_DELETED");
        deleted.put("messageId", messageId);
        deleted.put("chatId", chatId);

        messagingTemplate.convertAndSendToUser(senderId, "/queue/messages", deleted);
        messagingTemplate.convertAndSendToUser(userId, "/queue/messages", deleted);

        log.info("Message {} deleted after being read by {}", messageId, userId);
    }

    /* =========================================================
       PENDING MESSAGE DELIVERY
       ========================================================= */

    @Transactional
    public void deliverPendingMessages(String userId) {
        List<com.chat.anonymous_chat.model.entity.Message> pending =
                messageRepository.findByReceiverIdAndDeliveredFalse(userId);

        if (pending.isEmpty()) return;

        log.info("Delivering {} pending messages to {}", pending.size(), userId);

        for (com.chat.anonymous_chat.model.entity.Message msg : pending) {
            Optional<com.chat.anonymous_chat.model.entity.UserSession> senderOpt =
                    userSessionService.findByUserId(msg.getSenderId());

            Map<String, Object> payload = new HashMap<>();
            payload.put("type", "MESSAGE");
            payload.put("messageId", msg.getId().toString());
            payload.put("chatId", msg.getChatId());
            payload.put("senderId", msg.getSenderId());
            payload.put("senderName", senderOpt.map(s -> s.getDisplayName()).orElse("Unknown"));
            payload.put("senderShareable", senderOpt.map(s -> s.getFullShareable()).orElse(""));
            payload.put("receiverId", userId);
            payload.put("content", msg.getContent());
            payload.put("timestamp", msg.getCreatedAt().toString());

            try {
                messagingTemplate.convertAndSendToUser(userId, "/queue/messages", payload);
                msg.setDelivered(true);
                messageRepository.save(msg);
            } catch (Exception e) {
                log.error("Failed to deliver pending message {} to {}", msg.getId(), userId, e);
            }
        }
    }

    /* =========================================================
       CLEANUP
       ========================================================= */

    @Scheduled(fixedRate = 86_400_000) // once per day
    @Transactional
    public void cleanupExpiredMessages() {
        int deleted = messageRepository
                .deleteExpiredMessages(LocalDateTime.now());

        if (deleted > 0) {
            log.info("Cleaned up {} expired messages", deleted);
        }
    }

    /* =========================================================
       HELPERS
       ========================================================= */

    private Map<String, Object> error(String msg) {
        Map<String, Object> m = new HashMap<>();
        m.put("type", "ERROR");
        m.put("message", msg);
        m.put("timestamp", LocalDateTime.now().toString());
        return m;
    }

    private String generateChatId(String a, String b) {
        return (a.compareTo(b) < 0) ? a + "_" + b : b + "_" + a;
    }

    private String extractOtherUserId(String chatId, String me) {
        String[] p = chatId.split("_");
        if (p.length != 2) return null;
        return p[0].equals(me) ? p[1] : p[1].equals(me) ? p[0] : null;
    }
}
