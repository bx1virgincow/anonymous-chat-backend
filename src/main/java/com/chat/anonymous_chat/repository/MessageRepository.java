package com.chat.anonymous_chat.repository;


import com.chat.anonymous_chat.model.entity.Message;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    // find messages between users
    List<Message> findBySenderIdAndReceiverIdOrderByCreatedAtAsc(String senderId, String receiverId);

    // find all messages for a user (sent or received)
    List<Message> findBySenderIdOrReceiverIdOrderByCreatedAtDesc(String userId1, String userId2);

    // find undelivered messages for a user
    List<Message> findByReceiverIdAndDeliveredFalse(String receiverId);

    // find expired messages
    List<Message> findByExpiresAtBefore(LocalDateTime dateTime);

    // Delete expired messages
    @Modifying
    @Transactional
    @Query("DELETE FROM Message m WHERE m.expiresAt < :currentTime")
    void deleteExpiredMessages(LocalDateTime currentTime);

    //find messages in specific chat
    List<Message> findByChatIdOrderByCreatedAtAsc(String chatId);
}
