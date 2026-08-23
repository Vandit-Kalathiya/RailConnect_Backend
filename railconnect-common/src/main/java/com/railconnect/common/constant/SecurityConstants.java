package com.railconnect.common.constant;

public final class SecurityConstants {
    private SecurityConstants() {}

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";
    public static final String USER_EMAIL_HEADER = "X-User-Email";
    public static final String MFA_VERIFIED_HEADER = "X-Mfa-Verified";
    public static final String DEVICE_ID_HEADER = "X-Device-Id";

    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_OPERATOR = "ROLE_OPERATOR";
    public static final String ROLE_DISPATCHER = "ROLE_DISPATCHER";
    public static final String ROLE_STATION_MASTER = "ROLE_STATION_MASTER";
    public static final String ROLE_SUPPORT = "ROLE_SUPPORT";
    public static final String ROLE_ANALYST = "ROLE_ANALYST";
    public static final String ROLE_SYSTEM = "ROLE_SYSTEM";

    public static final String CLAIM_USER_ID = "userId";
    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_EMAIL_VERIFIED = "emailVerified";
    public static final String CLAIM_PHONE_VERIFIED = "phoneVerified";
    public static final String CLAIM_MFA_VERIFIED = "mfaVerified";
    public static final String CLAIM_SECRET_VERSION = "secretVersion";
}

