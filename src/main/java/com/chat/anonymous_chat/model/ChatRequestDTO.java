package com.chat.anonymous_chat.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequestDTO {
    private String type;
    private String targetShareCode;
    private String messageContent;
    private String chatId;
    private String senderId;
}
