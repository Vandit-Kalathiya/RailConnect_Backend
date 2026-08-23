package com.railconnect.common.aspect;

import com.railconnect.common.annotation.RequireAdmin;
import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.context.UserContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Spring AOP Aspect that intercepts methods/classes annotated with @RequireRoles, @RequireAdmin,
 * or @RequireAuthenticated, and validates permissions against UserContext.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityAuthorizationAspect {

    @Before("@annotation(requireAdmin) || @within(requireAdmin)")
    public void validateAdmin(JoinPoint joinPoint, RequireAdmin requireAdmin) {
        UserContext.requireAdmin();
    }

    @Before("@annotation(requireRoles) || @within(requireRoles)")
    public void validateRoles(JoinPoint joinPoint, RequireRoles requireRoles) {
        if (requireRoles != null && requireRoles.value() != null && requireRoles.value().length > 0) {
            UserContext.requireAnyRole(requireRoles.value());
        } else {
            UserContext.requireAuthenticated();
        }
    }

    @Before("@annotation(requireAuth) || @within(requireAuth)")
    public void validateAuthenticated(JoinPoint joinPoint, RequireAuthenticated requireAuth) {
        UserContext.requireAuthenticated();
    }
}
