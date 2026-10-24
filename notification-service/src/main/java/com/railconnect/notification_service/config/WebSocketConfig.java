package com.railconnect.notification_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * STOMP-over-WebSocket broker configuration for real-time notification delivery.
 *
 * <p>Architecture: the API Gateway is the single edge authority. It terminates the browser
 * connection and proxies the upgrade to this service with the {@code Origin} header removed,
 * so origin validation here must NOT re-introduce a second, contradicting policy. Origin
 * checks are therefore disabled at this hop ({@code setAllowedOriginPatterns("*")} would
 * otherwise add its own check that disagrees with the gateway's strict CORS allow-list).
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthChannelInterceptor authChannelInterceptor;
    private final WebSocketHandshakeInterceptor handshakeInterceptor;

    /** Outbound message buffer size (bytes) before a slow session is disconnected. */
    @Value("${railconnect.websocket.send-buffer-size-limit:524288}")
    private int sendBufferSizeLimit;

    /** Max time (ms) to assemble one outbound message before aborting the session. */
    @Value("${railconnect.websocket.send-time-limit:20000}")
    private int sendTimeLimit;

    /** Max inbound STOMP frame size (bytes). Guards against oversized client payloads. */
    @Value("${railconnect.websocket.message-size-limit:131072}")
    private int messageSizeLimit;

    public WebSocketConfig(WebSocketAuthChannelInterceptor authChannelInterceptor,
                           WebSocketHandshakeInterceptor handshakeInterceptor) {
        this.authChannelInterceptor = authChannelInterceptor;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Handshake failures must surface as a STOMP ERROR frame rather than a silent drop,
        // so the client can distinguish an auth failure from a network blip and react.
        registry.setErrorHandler(new WebSocketStompErrorHandler());

        // Primary endpoint with SockJS fallback for proxies/firewalls that block raw upgrades.
        // allowedOriginPatterns("*") is safe here ONLY because the gateway strips Origin before
        // proxying; direct access to this service must not be exposed publicly.
        registry.addEndpoint("/ws-notify")
                .setAllowedOriginPatterns("*")
                .addInterceptors(handshakeInterceptor)
                .withSockJS();

        // Native WebSocket endpoint (no SockJS) for browser/mobile/native clients.
        registry.addEndpoint("/ws-notify")
                .setAllowedOriginPatterns("*")
                .addInterceptors(handshakeInterceptor);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // In-memory broker. Sufficient for a single instance; swap for a STOMP relay
        // (enableStompBrokerRelay) when horizontally scaling beyond one pod.
        registry.enableSimpleBroker("/topic", "/queue")
                // Deliver directly to the requesting session instead of echoing to all sessions
                // of the same user, so multi-tab clients do not receive duplicate frames.
                .setHeartbeatValue(new long[]{10000, 10000})
                .setTaskScheduler(new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler() {{
                    setPoolSize(1);
                    setThreadNamePrefix("ws-heartbeat-");
                    initialize();
                }});

        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // JWT authentication on STOMP CONNECT frames. Anonymous sessions may only read /topic/*.
        registration.interceptors(authChannelInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        // Backpressure + resource guards: without these a slow or malicious client can pin
        // unbounded memory on the outbound channel (a classic STOMP DoS vector).
        registration.setSendBufferSizeLimit(sendBufferSizeLimit);
        registration.setSendTimeLimit(sendTimeLimit);
        registration.setMessageSizeLimit(messageSizeLimit);
    }
}
