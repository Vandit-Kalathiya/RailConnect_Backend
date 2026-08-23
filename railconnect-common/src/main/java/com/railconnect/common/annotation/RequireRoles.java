package com.railconnect.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declarative annotation to enforce Role-Based Access Control on controller endpoints or service methods.
 * By default, ROLE_ADMIN and ROLE_SYSTEM always satisfy the requirement.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRoles {
    /**
     * Allowed roles for this method/class (e.g. {"ROLE_OPERATOR", "ROLE_DISPATCHER"}).
     * If the current user has any of these roles (or is ROLE_ADMIN), access is granted.
     */
    String[] value();
}
