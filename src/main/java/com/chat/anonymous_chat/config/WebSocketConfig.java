package com.chat.anonymous_chat.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public  void configureMessageBroker(MessageBrokerRegistry config){
        // enable a simple in-memory message broker
        config.enableSimpleBroker("/topic", "/queue");

        // set application destination prefix
        config.setApplicationDestinationPrefixes("/app");

        // configure user destination prefix for private messages
        config.setUserDestinationPrefix("/user");
    }

    @Override
    public  void registerStompEndpoints(StompEndpointRegistry registry){
        // register websocket endpoint
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*") // in prod, specify frontend domain
                .withSockJS(); // fallback for browsers that don't support web socket

        // register websocket for native websocket clients
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*");
    }

}
