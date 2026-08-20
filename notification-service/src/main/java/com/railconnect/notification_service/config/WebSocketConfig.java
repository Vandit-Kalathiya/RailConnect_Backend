package com.railconnect.notification_service.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthChannelInterceptor authChannelInterceptor;
    private final WebSocketHandshakeInterceptor handshakeInterceptor;

    public WebSocketConfig(WebSocketAuthChannelInterceptor authChannelInterceptor,
                           WebSocketHandshakeInterceptor handshakeInterceptor) {
        this.authChannelInterceptor = authChannelInterceptor;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Primary endpoint with SockJS fallback support
        registry.addEndpoint("/ws-notify")
                .setAllowedOriginPatterns("*")
                .addInterceptors(handshakeInterceptor)
                .withSockJS();

        // Direct WebSocket endpoint without SockJS (for pure WebSocket/mobile/native clients)
        registry.addEndpoint("/ws-notify")
                .setAllowedOriginPatterns("*")
                .addInterceptors(handshakeInterceptor);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Enable in-memory message broker with prefixes for broadcast topics and user queues
        registry.enableSimpleBroker("/topic", "/queue");

        // Prefix for messages originating from client towards @MessageMapping endpoints
        registry.setApplicationDestinationPrefixes("/app");

        // Destination prefix used for user-specific point-to-point queues (e.g. /user/queue/notifications)
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Attach JWT authentication interceptor to inspect incoming STOMP CONNECT frames
        registration.interceptors(authChannelInterceptor);
    }
}
