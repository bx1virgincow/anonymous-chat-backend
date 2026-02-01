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
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String senderId; // internal user id

    @Column(nullable = false)
    private String receiverId; // internal user id

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean delivered = false;

    @Column(nullable = false)
    private String chatId; // could be "user1_user2" format for grouping messages in conversation

    @PrePersist
    protected  void onCreate(){
        createdAt = LocalDateTime.now();
        //set default expiration if not set
        if(expiresAt == null){
            expiresAt = LocalDateTime.now().plusMinutes(1);
        }
    }
}
