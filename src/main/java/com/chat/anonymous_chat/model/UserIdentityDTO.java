package com.chat.anonymous_chat.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserIdentityDTO {
    private String userId;
    private String displayName;
    private String shareCode;
    private String fullShareable;
    private boolean isNewUser;
}
