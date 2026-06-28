package com.chat.anonymous_chat.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "messages")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Message {
    @Id
    // Remove AUTO generation - allow manual setting
    private UUID id;

    @Column(nullable = false)
    private String senderId;

    @Column(nullable = false)
    private String receiverId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean delivered = false;

    @Column(nullable = false)
    private String chatId;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();

        // Only generate ID if not already set
        if (id == null) {
            id = UUID.randomUUID();
        }

        // Set default expiration if not set
        if (expiresAt == null) {
            expiresAt = LocalDateTime.now().plusMinutes(1);
        }
    }
}