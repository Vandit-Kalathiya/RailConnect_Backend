package com.railconnect.common.filter;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class UserContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String userId = request.getHeader(SecurityConstants.USER_ID_HEADER);
            String email = request.getHeader(SecurityConstants.USER_EMAIL_HEADER);
            String rolesHeader = request.getHeader(SecurityConstants.USER_ROLES_HEADER);
            String mfaHeader = request.getHeader(SecurityConstants.MFA_VERIFIED_HEADER);

            if (userId != null && !userId.isBlank()) {
                List<String> roles = Collections.emptyList();
                if (rolesHeader != null && !rolesHeader.isBlank()) {
                    roles = Arrays.stream(rolesHeader.split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .toList();
                }
                boolean mfaVerified = Boolean.parseBoolean(mfaHeader);
                UserContext.set(userId, email, roles, mfaVerified);
            }

            filterChain.doFilter(request, response);
        } finally {
            UserContext.clear();
        }
    }
}
