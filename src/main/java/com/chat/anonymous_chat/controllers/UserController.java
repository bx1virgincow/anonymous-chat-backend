package com.chat.anonymous_chat.controllers;

import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Slf4j
public class UserController {

    private final UserSessionService userSessionService;

    /* =========================================================
       REGISTER
       ========================================================= */

    @PostMapping("/register")
    public ResponseEntity<UserIdentityDTO> register() {
        return ResponseEntity.ok(
                userSessionService.createAnonymousUser()
        );
    }

    /* =========================================================
       LOOKUP
       ========================================================= */

    @GetMapping("/{userId}")
    public ResponseEntity<UserSession> get(@PathVariable String userId) {
        return userSessionService.findByUserId(userId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /* =========================================================
       VERIFY
       ========================================================= */

    @GetMapping("/verify/{userId}")
    public ResponseEntity<Map<String, Object>> verify(@PathVariable String userId) {
        boolean exists =
                userSessionService.findByUserId(userId).isPresent();

        return ResponseEntity.ok(
                Map.of(
                        "userId", userId,
                        "exists", exists
                )
        );
    }
}
