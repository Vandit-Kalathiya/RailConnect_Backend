package com.railconnect.common.aspect;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.context.UserContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;

/**
 * Spring AOP Aspect that intercepts methods/classes annotated with @RequireRoles, @RequireAdmin,
 * or @RequireAuthenticated, and validates permissions against UserContext.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityAuthorizationAspect {

    @Before("@annotation(com.railconnect.common.annotation.RequireAdmin) || @within(com.railconnect.common.annotation.RequireAdmin)")
    public void validateAdmin() {
        UserContext.requireAdmin();
    }

    @Before("@annotation(com.railconnect.common.annotation.RequireRoles) || @within(com.railconnect.common.annotation.RequireRoles)")
    public void validateRoles(JoinPoint joinPoint) {
        // Resolve directly from the target method/class instead of binding via `||` in the pointcut,
        // because an OR-bound parameter evaluates to null when only @annotation or @within matches.
        RequireRoles requireRoles = resolveAnnotation(joinPoint, RequireRoles.class);
        if (requireRoles != null && requireRoles.value() != null && requireRoles.value().length > 0) {
            UserContext.requireAnyRole(requireRoles.value());
        } else {
            UserContext.requireAuthenticated();
        }
    }

    @Before("@annotation(com.railconnect.common.annotation.RequireAuthenticated) || @within(com.railconnect.common.annotation.RequireAuthenticated)")
    public void validateAuthenticated() {
        UserContext.requireAuthenticated();
    }

    private <A extends Annotation> A resolveAnnotation(JoinPoint joinPoint, Class<A> annotationType) {
        if (joinPoint.getSignature() instanceof MethodSignature signature) {
            Method method = signature.getMethod();
            Class<?> targetClass = joinPoint.getTarget() != null
                    ? joinPoint.getTarget().getClass()
                    : signature.getDeclaringType();
            Method specificMethod = AopUtils.getMostSpecificMethod(method, targetClass);
            A onMethod = AnnotatedElementUtils.findMergedAnnotation(specificMethod, annotationType);
            if (onMethod != null) {
                return onMethod;
            }
            if (targetClass != null) {
                return AnnotatedElementUtils.findMergedAnnotation(targetClass, annotationType);
            }
        }
        return null;
    }
}
