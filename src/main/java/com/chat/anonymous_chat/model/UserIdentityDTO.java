package com.chat.anonymous_chat.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserIdentityDTO {
    private String userId;
    private String displayName;
    private String shareCode;
    private String fullShareable;
    private boolean isNewUser;
}
