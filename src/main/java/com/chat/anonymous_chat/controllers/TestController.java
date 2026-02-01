package com.chat.anonymous_chat.controllers;

import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
public class TestController {

    private final UserSessionService userSessionService;

    @GetMapping("/health")
    public Map<String, String> healthCheck() {
        Map<String, String> response = new HashMap<>();
        response.put("status", "UP");
        response.put("service", "Anonymous Chat");
        return response;
    }

    @GetMapping("/create-test-user")
    public Map<String, Object> createTestUser() {
        var userIdentity = userSessionService.createAnonymousUser();

        Map<String, Object> response = new HashMap<>();
        response.put("userId", userIdentity.getUserId());
        response.put("displayName", userIdentity.getDisplayName());
        response.put("shareCode", userIdentity.getShareCode());
        response.put("fullShareable", userIdentity.getFullShareable());
        response.put("message", "Test user created successfully");

        return response;
    }
}