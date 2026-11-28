package com.railconnect.common.aspect;

import com.railconnect.common.annotation.RequireAdmin;
import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.exception.ForbiddenException;
import com.railconnect.common.exception.UnauthorizedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityAuthorizationAspectTest {

    private final MethodAnnotatedTarget methodTarget = createProxy(new MethodAnnotatedTarget());
    private final ClassAnnotatedTarget classTarget = createProxy(new ClassAnnotatedTarget());

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void methodRequireRolesRejectsAnonymousWithUnauthorized() {
        assertThrows(UnauthorizedException.class, methodTarget::operatorOnly);
    }

    @Test
    void methodRequireRolesRejectsWrongRoleWithForbidden() {
        UserContext.set("u1", "u1@example.com", List.of(SecurityConstants.ROLE_USER), false);
        assertThrows(ForbiddenException.class, methodTarget::operatorOnly);
    }

    @Test
    void methodRequireRolesAllowsMatchingRoleAndAdmin() {
        UserContext.set("op1", "op1@example.com", List.of(SecurityConstants.ROLE_OPERATOR), true);
        assertEquals("ok", methodTarget.operatorOnly());

        UserContext.set("adm1", "adm1@example.com", List.of(SecurityConstants.ROLE_ADMIN), true);
        assertEquals("ok", methodTarget.operatorOnly());
    }

    @Test
    void methodRequireAdminRejectsNonAdminAndAllowsAdmin() {
        UserContext.set("op1", "op1@example.com", List.of(SecurityConstants.ROLE_OPERATOR), true);
        assertThrows(ForbiddenException.class, methodTarget::adminOnly);

        UserContext.set("adm1", "adm1@example.com", List.of(SecurityConstants.ROLE_ADMIN), true);
        assertEquals("admin-ok", methodTarget.adminOnly());
    }

    @Test
    void methodRequireAuthenticatedRejectsAnonymousAndAllowsUser() {
        assertThrows(UnauthorizedException.class, methodTarget::authenticatedOnly);

        UserContext.set("u1", "u1@example.com", List.of(SecurityConstants.ROLE_USER), false);
        assertEquals("auth-ok", methodTarget.authenticatedOnly());
    }

    @Test
    void classLevelRequireRolesAppliesAndMethodOverrideTakesPrecedence() {
        UserContext.set("u1", "u1@example.com", List.of(SecurityConstants.ROLE_USER), false);
        assertThrows(ForbiddenException.class, classTarget::inheritedClassRole);

        UserContext.set("an1", "an1@example.com", List.of(SecurityConstants.ROLE_ANALYST), true);
        assertEquals("class-ok", classTarget.inheritedClassRole());
        assertThrows(ForbiddenException.class, classTarget::overriddenToOperator);

        UserContext.set("op1", "op1@example.com", List.of(SecurityConstants.ROLE_OPERATOR), true);
        assertEquals("override-ok", classTarget.overriddenToOperator());
    }

    private static <T> T createProxy(T target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAspect(new SecurityAuthorizationAspect());
        return factory.getProxy();
    }

    static class MethodAnnotatedTarget {
        @RequireRoles({SecurityConstants.ROLE_OPERATOR})
        public String operatorOnly() {
            return "ok";
        }

        @RequireAdmin
        public String adminOnly() {
            return "admin-ok";
        }

        @RequireAuthenticated
        public String authenticatedOnly() {
            return "auth-ok";
        }
    }

    @RequireRoles({SecurityConstants.ROLE_ANALYST})
    static class ClassAnnotatedTarget {
        public String inheritedClassRole() {
            return "class-ok";
        }

        @RequireRoles({SecurityConstants.ROLE_OPERATOR})
        public String overriddenToOperator() {
            return "override-ok";
        }
    }
}
