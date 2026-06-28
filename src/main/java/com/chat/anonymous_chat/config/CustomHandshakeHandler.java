package com.chat.anonymous_chat.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

import java.security.Principal;
import java.util.Map;

@Component
@Slf4j
public class CustomHandshakeHandler extends DefaultHandshakeHandler {

    @Override
    protected Principal determineUser(
            ServerHttpRequest request,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ){
        String userId = (String) attributes.get("userId");
        if(userId != null && !userId.isBlank()){
            log.info("SETTING STOMP principal {}", userId);
            return ()-> userId;
        }

        return super.determineUser(request, wsHandler, attributes);
    }

}
