package com.railconnect.common.filter;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 3)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Value("${spring.application.name:service}")
    private String applicationName;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        long startTime = System.currentTimeMillis();
        String method = request.getMethod();
        String uri = request.getRequestURI();
        String query = request.getQueryString();
        String fullPath = query != null ? uri + "?" + query : uri;
        String correlationId = request.getHeader(SecurityConstants.CORRELATION_ID_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = "none";
        }

        // Skip verbose logging for internal healthcheck polling if desired
        boolean isActuator = uri.startsWith("/actuator");

        String serviceTag = applicationName != null ? applicationName.toUpperCase() : "SERVICE";
        String userInfo = UserContext.getUserId() != null 
                ? "User: " + (UserContext.getEmail() != null ? UserContext.getEmail() : UserContext.getUserId()) + " " + UserContext.getRoles() 
                : "User: Anonymous";

        if (!isActuator) {
            log.info("[{}] --> {} {} | {} | CorrelationId: {}", serviceTag, method, fullPath, userInfo, correlationId);
        }

        try {
            com.railconnect.common.context.CorrelationContext.setCorrelationId(correlationId);
            filterChain.doFilter(request, response);
        } finally {
            com.railconnect.common.context.CorrelationContext.clear();
            long duration = System.currentTimeMillis() - startTime;
            int status = response.getStatus();
            if (!isActuator) {
                log.info("[{}] <-- {} {} | Status: {} | Duration: {}ms | CorrelationId: {}", 
                        serviceTag, method, fullPath, status, duration, correlationId);
            }
        }
    }
}
