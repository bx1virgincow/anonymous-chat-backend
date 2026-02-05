package com.chat.anonymous_chat.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class WebSocketHandshakeInterceptor implements HandshakeInterceptor {

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) throws Exception {

        // Extract userId from HTTP headers
        List<String> userIdHeader = request.getHeaders().get("userId");

        if (userIdHeader != null && !userIdHeader.isEmpty()) {
            String userId = userIdHeader.get(0);

            // Store userId in session attributes so WebSocketEventListener can access it
            attributes.put("userId", userId);

            log.info("WebSocket handshake: userId={} captured from header", userId);
        } else {
            log.warn("WebSocket handshake: No userId header found");
        }

        return true; // Allow handshake to proceed
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // Nothing needed here
    }
}