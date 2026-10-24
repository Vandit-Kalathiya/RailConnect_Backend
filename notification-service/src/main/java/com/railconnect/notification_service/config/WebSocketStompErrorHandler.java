package com.railconnect.notification_service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import java.nio.charset.StandardCharsets;

/**
 * Surfaces STOMP-level handshake and protocol failures as explicit ERROR frames.
 *
 * <p>Without this, an authentication or subscription failure closes the connection with no
 * diagnostic, which the client cannot distinguish from a transient network drop. That makes
 * the client retry forever against a failure that will never succeed (for example an expired
 * token), instead of refreshing credentials and reconnecting.
 */
public class WebSocketStompErrorHandler extends StompSubProtocolErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(WebSocketStompErrorHandler.class);

    @Override
    public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage,
                                                              Throwable ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        String code = "PROCESSING_ERROR";

        if (cause instanceof SecurityException) {
            code = "ACCESS_DENIED";
        } else if (cause instanceof IllegalArgumentException) {
            code = "INVALID_FRAME";
        }

        log.warn(">> [WS ERROR] STOMP client message processing failed ({}): {}", code, cause.getMessage());
        return buildErrorFrame(code, cause.getMessage());
    }

    @Override
    protected Message<byte[]> handleInternal(StompHeaderAccessor errorHeaderAccessor,
                                             byte[] errorPayload,
                                             Throwable cause,
                                             StompHeaderAccessor clientHeaderAccessor) {
        // Let Spring's default internal handling run first, then tag the frame with a machine
        // readable code so the client can branch on it.
        Message<byte[]> base = super.handleInternal(errorHeaderAccessor, errorPayload, cause, clientHeaderAccessor);
        if (base == null) {
            return buildErrorFrame("INTERNAL_ERROR", cause != null ? cause.getMessage() : "Broker error");
        }
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(base);
        accessor.setHeader("x-error-code", "INTERNAL_ERROR");
        return MessageBuilder.createMessage(base.getPayload(), accessor.getMessageHeaders());
    }

    private Message<byte[]> buildErrorFrame(String code, String message) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
        accessor.setMessage(message != null ? message : code);
        accessor.setHeader("x-error-code", code);
        accessor.setLeaveMutable(true);
        String body = message != null ? message : code;
        return MessageBuilder.createMessage(body.getBytes(StandardCharsets.UTF_8), accessor.getMessageHeaders());
    }
}
