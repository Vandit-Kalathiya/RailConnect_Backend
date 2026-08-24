package com.railconnect.common.context;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.ForbiddenException;
import com.railconnect.common.exception.UnauthorizedException;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class UserContext {

    private static final ThreadLocal<UserAuthInfo> CURRENT_USER = new ThreadLocal<>();

    private UserContext() {}

    public static void set(String userId, String email, List<String> roles, boolean mfaVerified) {
        CURRENT_USER.set(new UserAuthInfo(userId, email, roles != null ? roles : Collections.emptyList(), mfaVerified));
    }

    public static UserAuthInfo get() {
        return CURRENT_USER.get();
    }

    public static String getUserId() {
        UserAuthInfo info = CURRENT_USER.get();
        return info != null ? info.userId() : null;
    }

    public static String getEmail() {
        UserAuthInfo info = CURRENT_USER.get();
        return info != null ? info.email() : null;
    }

    public static List<String> getRoles() {
        UserAuthInfo info = CURRENT_USER.get();
        return info != null ? info.roles() : Collections.emptyList();
    }

    public static boolean isMfaVerified() {
        UserAuthInfo info = CURRENT_USER.get();
        return info != null && info.mfaVerified();
    }

    public static boolean isAuthenticated() {
        return CURRENT_USER.get() != null && getUserId() != null && !getUserId().isBlank();
    }

    public static boolean hasRole(String role) {
        UserAuthInfo info = CURRENT_USER.get();
        if (info == null || info.roles() == null) {
            return false;
        }
        String normalizedRole = role.startsWith("ROLE_") ? role : "ROLE_" + role;
        return info.roles().contains(role) || info.roles().contains(normalizedRole);
    }

    public static boolean hasAnyRole(String... roles) {
        if (roles == null || roles.length == 0) {
            return false;
        }
        for (String role : roles) {
            if (hasRole(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Admin or System role has supreme superuser access over everything.
     */
    public static boolean isAdmin() {
        return hasRole(SecurityConstants.ROLE_ADMIN) 
                || hasRole("ADMIN") 
                || hasRole(SecurityConstants.ROLE_SYSTEM) 
                || hasRole("SYSTEM");
    }

    public static boolean isOperator() {
        return isAdmin() 
                || hasRole(SecurityConstants.ROLE_OPERATOR) 
                || hasRole("OPERATOR")
                || hasRole(SecurityConstants.ROLE_DISPATCHER)
                || hasRole("DISPATCHER");
    }

    public static boolean isSupport() {
        return isAdmin() 
                || hasRole(SecurityConstants.ROLE_SUPPORT) 
                || hasRole("SUPPORT");
    }

    public static boolean isStationMaster() {
        return isOperator() 
                || hasRole(SecurityConstants.ROLE_STATION_MASTER) 
                || hasRole("STATION_MASTER");
    }

    public static boolean isOwner(String targetUserId) {
        String currentUserId = getUserId();
        if (currentUserId != null && "me".equalsIgnoreCase(targetUserId)) {
            return true;
        }
        return currentUserId != null && currentUserId.equals(targetUserId);
    }

    public static boolean isOwnerOrAdmin(String targetUserId) {
        return isAdmin() || isOwner(targetUserId);
    }

    public static void requireAuthenticated() {
        if (!isAuthenticated()) {
            throw new UnauthorizedException("Authentication is required to access this resource");
        }
    }

    public static void requireAdmin() {
        requireAuthenticated();
        if (!isAdmin()) {
            throw new ForbiddenException("Access denied: Administrative privileges required");
        }
    }

    public static void requireOperatorOrAdmin() {
        requireAuthenticated();
        if (!isOperator()) {
            throw new ForbiddenException("Access denied: Operations or Administrative privileges required");
        }
    }

    public static void requireSupportOrAdmin() {
        requireAuthenticated();
        if (!isSupport()) {
            throw new ForbiddenException("Access denied: Support or Administrative privileges required");
        }
    }

    public static void requireAnyRole(String... roles) {
        requireAuthenticated();
        if (isAdmin()) {
            return; // Admin always bypasses specific role requirement
        }
        if (!hasAnyRole(roles)) {
            throw new ForbiddenException("Access denied: One of the following roles is required: " + Arrays.toString(roles));
        }
    }

    public static void requireOwnerOrAdmin(String targetUserId) {
        requireAuthenticated();
        if (!isOwnerOrAdmin(targetUserId)) {
            throw new ForbiddenException("Access denied: You do not have permission to access or modify this resource");
        }
    }

    public static void clear() {
        CURRENT_USER.remove();
    }

    public record UserAuthInfo(String userId, String email, List<String> roles, boolean mfaVerified) {
        public boolean hasRole(String role) {
            if (roles == null) return false;
            String normalizedRole = role.startsWith("ROLE_") ? role : "ROLE_" + role;
            return roles.contains(role) || roles.contains(normalizedRole);
        }
    }
}
