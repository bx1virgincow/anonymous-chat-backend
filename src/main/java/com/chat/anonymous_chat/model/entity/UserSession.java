package com.chat.anonymous_chat.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_sessions")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserSession {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String userId;

    @Column(nullable = false)
    private String displayName;

    @Column(nullable = false, unique = true)
    private String shareCode;

    @Column(unique = true, nullable = false)
    private String fullShareable;

    @Column(name = "websocket_session_id")
    private String websocketSessionId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime lastSeenAt;

    @Column(nullable = false)
    private boolean isOnline = false;

    @PrePersist
    protected  void onCreate(){
        createdAt = LocalDateTime.now();
        lastSeenAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate(){
        lastSeenAt = LocalDateTime.now();
    }

    // helper method to get full sharable code
    public String getFullShareable(){
        return displayName + "#" + shareCode;
    }
}
