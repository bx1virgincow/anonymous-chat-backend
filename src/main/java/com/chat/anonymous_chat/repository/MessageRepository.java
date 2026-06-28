package com.chat.anonymous_chat.repository;

import com.chat.anonymous_chat.model.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {

    /**
     * Find all messages in a chat
     */
    List<Message> findByChatIdOrderByCreatedAtAsc(String chatId);

    /**
     * Find all messages between two users
     */
    @Query("SELECT m FROM Message m WHERE " +
            "(m.senderId = :userId1 AND m.receiverId = :userId2) OR " +
            "(m.senderId = :userId2 AND m.receiverId = :userId1) " +
            "ORDER BY m.createdAt ASC")
    List<Message> findMessagesBetweenUsers(
            @Param("userId1") String userId1,
            @Param("userId2") String userId2
    );

    /**
     * Delete expired messages
     * Returns the number of deleted messages
     */
    @Modifying
    @Query("DELETE FROM Message m WHERE m.expiresAt < :now")
    int deleteExpiredMessages(@Param("now") LocalDateTime now);

    /**
     * Find undelivered messages for a user
     */
    List<Message> findByReceiverIdAndDeliveredFalse(String receiverId);

    /**
     * Count unread messages for a user in a chat
     */
    @Query("SELECT COUNT(m) FROM Message m WHERE m.receiverId = :userId AND m.chatId = :chatId")
    long countUnreadMessagesInChat(@Param("userId") String userId, @Param("chatId") String chatId);
}