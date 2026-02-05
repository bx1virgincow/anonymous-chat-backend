package com.chat.anonymous_chat.controllers;

import com.chat.anonymous_chat.model.UserIdentityDTO;
import com.chat.anonymous_chat.model.entity.UserSession;
import com.chat.anonymous_chat.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Slf4j
public class UserController {

    private final UserSessionService userSessionService;

    /** register a new anonymous user */
    @PostMapping("/register")
    public ResponseEntity<UserIdentityDTO> registerUser() {
        log.info("New user registration request");
        UserIdentityDTO newUser = userSessionService.createAnonymousUser();
        log.info("Registered new user: {}", newUser.getFullShareable());
        return ResponseEntity.ok(newUser);
    }

    /** Get user info by userId */
    @GetMapping("/{userId}")
    public ResponseEntity<UserSession> getUser(@PathVariable String userId) {
        Optional<UserSession> userOpt = userSessionService.findByUserId(userId);
        return userOpt.map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** Verify if user exists */
    @GetMapping("/verify/{userId}")
    public ResponseEntity<Map<String, Object>> verifyUser(@PathVariable String userId){
        log.info("Verifying user: {}", userId);
        boolean exists = userSessionService.findByUserId(userId).isPresent();

        Map<String, Object> response = new HashMap<>();
        response.put("exists", exists);
        response.put("userId", userId);

        return ResponseEntity.ok(response);

    }
    /**Delete a user (for cleanup or account reset).*/
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> deleteUser(@PathVariable String userId) {
        Optional<UserSession> userOpt = userSessionService.findByUserId(userId);
        if (userOpt.isPresent()) {
            // You can add a delete method in UserSessionRepository
            // e.g. userSessionRepository.delete(userOpt.get());
            log.info("Deleted user {}", userId);
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}