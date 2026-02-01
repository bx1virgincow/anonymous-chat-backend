package com.chat.anonymous_chat.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageDTO {
    private  String type;
    private String senderId;
    private String senderName;
    private String receiverId;
    private String content;
    private String messageId;
    private String expiresIn;
    private String timestamp;
}
