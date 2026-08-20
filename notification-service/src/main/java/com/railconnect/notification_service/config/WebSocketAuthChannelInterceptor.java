package com.railconnect.notification_service.config;

import com.railconnect.notification_service.security.JwtTokenValidator;
import com.railconnect.notification_service.security.StompPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(WebSocketAuthChannelInterceptor.class);

    private final JwtTokenValidator jwtTokenValidator;

    public WebSocketAuthChannelInterceptor(JwtTokenValidator jwtTokenValidator) {
        this.jwtTokenValidator = jwtTokenValidator;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            String token = extractToken(accessor);

            if (token != null && !token.isBlank()) {
                if (jwtTokenValidator.validateToken(token)) {
                    StompPrincipal principal = jwtTokenValidator.extractPrincipal(token);
                    accessor.setUser(principal);
                    log.info(">> [WS CONNECT] Authenticated STOMP session for user '{}' (roles={})",
                            principal.getName(), principal.getRoles());
                } else {
                    log.warn(">> [WS CONNECT WARN] Invalid or expired JWT token in STOMP CONNECT frame");
                }
            } else {
                // Check if an explicit userId was supplied for development / internal testing
                Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
                if (sessionAttributes != null && sessionAttributes.containsKey("userId")) {
                    String devUserId = (String) sessionAttributes.get("userId");
                    accessor.setUser(new StompPrincipal(devUserId, devUserId + "@railconnect.local", null));
                    log.info(">> [WS CONNECT] Anonymous/Dev STOMP session connected with userId '{}'", devUserId);
                } else {
                    log.info(">> [WS CONNECT] Unauthenticated STOMP session connected (can only access public /topic/*)");
                }
            }
        }

        return message;
    }

    private String extractToken(StompHeaderAccessor accessor) {
        // 1. Check STOMP Native Authorization Header: "Bearer <token>"
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }

        // 2. Check "token" or "X-Auth-Token" STOMP native header
        String rawToken = accessor.getFirstNativeHeader("token");
        if (rawToken != null && !rawToken.isBlank()) {
            return rawToken.trim();
        }
        rawToken = accessor.getFirstNativeHeader("X-Auth-Token");
        if (rawToken != null && !rawToken.isBlank()) {
            return rawToken.trim();
        }

        // 3. Fallback to handshake attributes (e.g. from ?token=... query parameter)
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
        if (sessionAttributes != null && sessionAttributes.containsKey("token")) {
            Object tokenObj = sessionAttributes.get("token");
            if (tokenObj instanceof String s && !s.isBlank()) {
                return s.trim();
            }
        }

        return null;
    }
}
