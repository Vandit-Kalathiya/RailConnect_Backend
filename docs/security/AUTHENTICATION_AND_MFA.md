# RailConnect — Authentication, MFA & Token Security Specification

## 1. Authentication Architecture

RailConnect implements a secure authentication pipeline utilizing **HS512 JWT Access Tokens**, **Opaque Refresh Tokens** with rotation and family revocation on reuse, and **Time-based One-Time Password (TOTP) Multi-Factor Authentication (MFA)** encrypted at rest with **AES-256 GCM**.

---

## 2. Token Specifications

### 2.1 JWT Access Tokens
- **Algorithm:** `HS512` (HMAC with SHA-512)
- **TTL:** 1 Hour (`3,600,000 ms`, configurable via `JWT_ACCESS_TOKEN_TTL_MS`)
- **Key Versioning:** Supports zero-downtime key rotation (`JWT_SECRET_VERSION=v1` and `JWT_PREVIOUS_SECRET`).
- **Claims Payload:**
  - `sub`: User ID (UUID)
  - `email`: User Email
  - `roles`: Array of assigned roles (e.g. `["ROLE_USER", "ROLE_DISPATCHER"]`)
  - `emailVerified`: Boolean
  - `phoneVerified`: Boolean
  - `mfaVerified`: Boolean
  - `iss`: `railconnect-user-service`
  - `iat`: Epoch seconds of issue
  - `exp`: Epoch seconds of expiration

### 2.2 Opaque Refresh Tokens
- **Format:** 32-byte cryptographically secure random token (Base64 URL-encoded).
- **Storage:** Persisted as SHA-256 hash in `railconnect_users.refresh_tokens`.
- **TTL:** 30 Days.
- **Rotation:** Each refresh token request revokes the presented token and issues a new refresh token linked to the chain (`replaced_by`).
- **Reuse Detection:** Presenting a revoked refresh token immediately invalidates the entire token family for the user and triggers a security alert.

---

## 3. Multi-Factor Authentication (MFA) Flow

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Gateway as API Gateway
    participant UserSvc as User Service
    participant Redis as Redis Cache

    User->>Gateway: POST /api/v1/auth/login (Credentials)
    Gateway->>UserSvc: Forward login request
    UserSvc->>UserSvc: Verify password hash
    alt MFA is Enabled
        UserSvc->>Redis: Store mfa:session:{token} -> userId (TTL 5m)
        UserSvc-->>User: 200 OK (mfaRequired=true, mfaSessionToken)
        User->>Gateway: POST /api/v1/auth/mfa/verify (mfaSessionToken, TOTP code)
        Gateway->>UserSvc: Forward MFA verification
        UserSvc->>UserSvc: Decrypt AES-GCM secret & verify TOTP (or backup code)
        UserSvc-->>User: 200 OK (accessToken, refreshToken, userDto)
    else MFA Disabled
        UserSvc-->>User: 200 OK (accessToken, refreshToken, userDto)
    end
```

### 3.1 MFA Setup & Activation
1. **Initiate Setup:** `POST /api/v1/auth/mfa/setup` generates a cryptographically random Base32 secret and an `otpauth://` QR Code Data URL.
2. **Confirm Activation:** `POST /api/v1/auth/mfa/confirm` accepts a TOTP code from Google Authenticator / Authy. Upon confirmation, 8 single-use alphanumeric backup codes are generated and returned.

---

## 4. Auth REST API Endpoints

| Method | Endpoint | Description | Auth Required |
| :--- | :--- | :--- | :---: |
| `POST` | `/api/v1/auth/register` | Register a new passenger account | No |
| `POST` | `/api/v1/auth/login` | Authenticate with email/phone & password | No |
| `POST` | `/api/v1/auth/mfa/verify` | Submit 6-digit TOTP code with `mfaSessionToken` | No |
| `POST` | `/api/v1/auth/refresh-token` | Exchange refresh token for new access token | No |
| `POST` | `/api/v1/auth/logout` | Revoke current refresh token session | Authenticated |
| `POST` | `/api/v1/auth/logout-all` | Revoke all active sessions across all devices | Authenticated |
| `GET` | `/api/v1/auth/sessions` | List all active sessions with IP and device info | Authenticated |
| `DELETE`| `/api/v1/auth/sessions/{id}`| Revoke a specific remote device session | Authenticated |
| `POST` | `/api/v1/auth/mfa/setup` | Generate TOTP secret and QR code URL | Authenticated |
| `POST` | `/api/v1/auth/mfa/confirm` | Activate MFA and obtain 8 backup recovery codes | Authenticated |
| `POST` | `/api/v1/auth/mfa/disable` | Disable MFA using password or TOTP confirmation | Authenticated |
| `POST` | `/api/v1/auth/bootstrap-admin` | Provision root Superadmin when zero admins exist | No (Master Key) |
