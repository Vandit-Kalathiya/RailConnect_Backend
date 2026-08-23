package com.railconnect.api_gateway.filter;

import com.railconnect.common.constant.SecurityConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

@Component
public class GlobalLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GlobalLoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startTime = System.currentTimeMillis();
        ServerHttpRequest request = exchange.getRequest();

        String method = request.getMethod() != null ? request.getMethod().name() : "UNKNOWN";
        String path = request.getURI().getRawPath();
        String query = request.getURI().getRawQuery();
        String fullPath = query != null ? path + "?" + query : path;

        InetSocketAddress remoteAddress = request.getRemoteAddress();
        String clientIp = remoteAddress != null && remoteAddress.getAddress() != null 
                ? remoteAddress.getAddress().getHostAddress() 
                : "unknown";

        String correlationId = request.getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = "none";
        }

        // Avoid spamming log with actuator health check polls
        boolean isActuator = path.startsWith("/actuator");

        final String finalCorrelationId = correlationId;

        if (!isActuator) {
            log.info("[API-GATEWAY] --> {} {} | Client: {} | CorrelationId: {}", 
                    method, fullPath, clientIp, finalCorrelationId);
        }

        return chain.filter(exchange).doFinally(signalType -> {
            long duration = System.currentTimeMillis() - startTime;
            HttpStatusCode statusCode = exchange.getResponse().getStatusCode();
            String statusStr = statusCode != null ? statusCode.toString() : "UNKNOWN";

            String userId = exchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ID_HEADER);
            String roles = exchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ROLES_HEADER);
            String userTag = (userId != null && !userId.isBlank()) 
                    ? " | User: " + userId + " [" + (roles != null ? roles : "") + "]" 
                    : "";

            if (!isActuator) {
                log.info("[API-GATEWAY] <-- {} {} | Status: {}{} | Duration: {}ms | CorrelationId: {}", 
                        method, fullPath, statusStr, userTag, duration, finalCorrelationId);
            }
        });
    }

    @Override
    public int getOrder() {
        // Runs immediately after CorrelationIdGlobalFilter (HIGHEST_PRECEDENCE)
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
