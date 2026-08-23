# RailConnect — Full-Stack API & WebSocket Integration Guide

> **Document Version:** `2.0.0-PROD`  
> **Target Audience:** Frontend Web & Mobile Engineering Teams (React, Next.js, React Native, Vue, Flutter)  
> **API Gateway Base URL:** `http://localhost:4000` (Production: `https://api.railconnect.io`)  
> **WebSocket STOMP Broker URL:** `ws://localhost:4000/ws-notify` (or SockJS fallback: `http://localhost:4000/ws-notify`)

---

## Table of Contents
1. [Architecture & Gateway Routing](#1-architecture--gateway-routing)
2. [Global Communication Protocols & Standards](#2-global-communication-protocols--standards)
   - [Standard Request Headers](#standard-request-headers)
   - [Unified Response Envelope (`ApiResponse<T>`)](#unified-response-envelope-apiresponset)
   - [Unified Pagination Envelope (`PageResponse<T>`)](#unified-pagination-envelope-pageresponset)
   - [Standard Error Envelope (`ApiError`)](#standard-error-envelope-apierror)
   - [HTTP Status Code Conventions](#http-status-code-conventions)
3. [Authentication & Authorization Lifecycle](#3-authentication--authorization-lifecycle)
4. [Complete REST API Specification](#4-complete-rest-api-specification)
   - [1. Authentication & Session Security Service (`/api/v1/auth`)](#1-authentication--session-security-service-apiv1auth)
   - [2. User Profile & Saved Entity Management (`/api/v1/users`)](#2-user-profile--saved-entity-management-apiv1users)
   - [3. Train Catalog, Stations & Inventory Service (`/api/v1/*`)](#3-train-catalog-stations--inventory-service-apiv1)
   - [4. Booking & PNR Reservation Service (`/api/v1/bookings`)](#4-booking--pnr-reservation-service-apiv1bookings)
   - [5. Payment, Refund & Gateway Service (`/api/v1/payments`)](#5-payment-refund--gateway-service-apiv1payments)
   - [6. Notification & Device Token Service (`/api/v1/notifications`)](#6-notification--device-token-service-apiv1notifications)
   - [7. Feedback & Review Service (`/api/v1/feedback`)](#7-feedback--review-service-apiv1feedback)
   - [8. AI Concierge & Predictive Insights Service (`/api/v1/ai`)](#8-ai-concierge--predictive-insights-service-apiv1ai)
5. [Real-Time WebSocket & STOMP Integration](#5-real-time-websocket--stomp-integration)
   - [Connection Handshake & Authentication](#connection-handshake--authentication)
   - [Subscription Channels Reference](#subscription-channels-reference)
   - [Payload Formats & Events](#payload-formats--events)
   - [Production TypeScript WebSocket Client Implementation](#production-typescript-websocket-client-implementation)
6. [Frontend Client Architecture Blueprint](#6-frontend-client-architecture-blueprint)
   - [Axios HTTP Client with Automatic Token Refresh & Tracing](#axios-http-client-with-automatic-token-refresh--tracing)
   - [Core TypeScript Data Contracts](#core-typescript-data-contracts)
   - [Form Validations & Constraints Reference](#form-validations--constraints-reference)

---

## 1. Architecture & Gateway Routing

All UI communication **MUST** pass through the centralized **API Gateway** on port `4000`. The frontend must never call individual microservice ports directly.

```mermaid
graph TD
    UI[Frontend Client: Web/Mobile] -->|HTTP / REST| GW[API Gateway: 4000]
    UI -->|WebSocket STOMP / SockJS| GW
    
    GW -->|/api/v1/auth/**, /api/v1/users/**| US[User Service :4001]
    GW -->|/api/v1/trains/**, /stations/**, /availability/**, /inventory/**, /waitlist/**| TC[Train Catalog Service :4002]
    GW -->|/api/v1/bookings/**| BS[Booking Service :4003]
    GW -->|/api/v1/payments/**| PS[Payment Service :4004]
    GW -->|/api/v1/notifications/**, /ws-notify/**| NS[Notification Service :4005]
    GW -->|/api/v1/feedback/**| FS[Feedback Service :4006]
    GW -->|/api/v1/ai/**| IS[Insight Service :4007]
```

### Gateway Routing Table

| Route Path Prefix | Target Microservice | Authentication Required | Notes |
| :--- | :--- | :---: | :--- |
| `/api/v1/auth/**` | User Service (`:4001`) | **Public** (except session/MFA management) | Login, register, OTP, refresh token |
| `/api/v1/users/**` | User Service (`:4001`) | **JWT Required** | User profiles, passengers, addresses |
| `/api/v1/trains/**` | Train Catalog (`:4002`) | **Public** | Train schedule and search |
| `/api/v1/stations/**` | Train Catalog (`:4002`) | **Public** | Station lookups |
| `/api/v1/availability/**` | Train Catalog (`:4002`) | **Public** | Real-time seat queries |
| `/api/v1/inventory/**` | Train Catalog (`:4002`) | **Public** | Seat hold, seat confirmation |
| `/api/v1/waitlist/**`, `/api/v1/rac/**` | Train Catalog (`:4002`) | **Public** | Waitlist/RAC calculation |
| `/api/v1/bookings/**` | Booking Service (`:4003`) | **JWT Required** | Booking creation, PNR queries, cancellation |
| `/api/v1/payments/**` | Payment Service (`:4004`) | **JWT Required** | Razorpay/Stripe checkout, verification, refunds |
| `/api/v1/notifications/**` | Notification Service (`:4005`) | **JWT Required** | Inbox, device registration |
| `/ws-notify/**` | Notification Service (`:4005`) | **JWT in STOMP CONNECT** | Real-time WebSocket notifications & updates |
| `/api/v1/feedback/**` | Feedback Service (`:4006`) | **JWT Required** | Ratings, reviews, moderation |
| `/api/v1/ai/**` | Insight Service (`:4007`) | **JWT Required** | AI Concierge, delay/price predictions |

---

## 2. Global Communication Protocols & Standards

### Standard Request Headers

| Header | Type | Required | Description |
| :--- | :--- | :---: | :--- |
| `Content-Type` | `string` | **Yes** (for POST/PUT) | Always `application/json` |
| `Accept` | `string` | Optional | Always `application/json` |
| `Authorization` | `string` | **Yes** (on protected routes) | Format: `Bearer <jwt_access_token>` |
| `X-Correlation-Id` | `UUID string` | **Recommended** | Unique tracing ID per user action (e.g. `c4b12d93-3d08-410a-8bf8-d3db64fce51a`). Echoed back in every response. |
| `X-Device-Id` | `string` | Optional | Client hardware/browser identifier for multi-session tracking |

> [!NOTE]
> When the API Gateway validates the JWT, it strips the raw signature and injects verified internal headers downstream: `X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-Mfa-Verified`. The UI team only needs to supply the standard `Authorization: Bearer <token>` header.

---

### Unified Response Envelope (`ApiResponse<T>`)

Every single REST API endpoint returns a standardized JSON wrapper:

```json
{
  "success": true,
  "message": "Operation completed successfully",
  "data": { ... },
  "error": null,
  "timestamp": "2026-08-19T12:00:00.000Z",
  "correlationId": "c4b12d93-3d08-410a-8bf8-d3db64fce51a"
}
```

### Unified Pagination Envelope (`PageResponse<T>`)

Endpoints returning paginated data wrap the inner `data` payload with `PageResponse`:

```json
{
  "success": true,
  "message": "User bookings retrieved successfully",
  "data": {
    "content": [ { ... }, { ... } ],
    "page": 0,
    "size": 10,
    "totalElements": 48,
    "totalPages": 5,
    "first": true,
    "last": false
  },
  "error": null,
  "timestamp": "2026-08-19T12:00:00.000Z",
  "correlationId": "c4b12d93-3d08-410a-8bf8-d3db64fce51a"
}
```

### Standard Error Envelope (`ApiError`)

When an HTTP status is `4xx` or `5xx`, `success` is `false`, `data` is `null`, and `error` contains error details:

```json
{
  "success": false,
  "message": null,
  "data": null,
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Input validation failed: travelDate must be in the future, passengers must not be empty",
    "details": [
      "travelDate: Travel date cannot be in the past",
      "passengers: At least one passenger is required"
    ],
    "timestamp": "2026-08-19T12:00:00.000Z"
  },
  "timestamp": "2026-08-19T12:00:00.000Z",
  "correlationId": "c4b12d93-3d08-410a-8bf8-d3db64fce51a"
}
```

### Standard Error Codes

| Error Code | HTTP Status | Meaning | Action for Frontend |
| :--- | :---: | :--- | :--- |
| `UNAUTHORIZED` | 401 | Access token missing, expired, or invalid signature | Attempt token refresh via `/api/v1/auth/refresh`; if it fails, redirect to `/login` |
| `FORBIDDEN` | 403 | Insufficient role permissions or accessing another user's private data | Display "Access Denied" banner or restrict UI navigation |
| `VALIDATION_FAILED` | 400 | Request body failed constraints (`@NotNull`, `@Pattern`, `@Size`) | Highlight invalid fields in forms using `error.details` |
| `RESOURCE_NOT_FOUND` | 404 | User, train, booking, or station ID does not exist | Show 404 Empty State screen |
| `CONFLICT` | 409 | Duplicate resource (e.g. Email already registered, seat already booked) | Alert user to retry or select different parameters |
| `PAYMENT_REQUIRED` | 402 | Payment failed or order expired | Redirect user to retry payment step |
| `RATE_LIMIT_EXCEEDED` | 429 | Too many requests in time window | Display "Please slow down" banner and exponential backoff |
| `INTERNAL_ERROR` | 500 | Unhandled server exception | Display generic error modal with correlation ID for support |

---

## 3. Authentication & Authorization Lifecycle

```mermaid
sequenceDiagram
    autonumber
    actor User as User / Frontend UI
    participant GW as API Gateway (:4000)
    participant Auth as User Auth Service (:4001)

    User->>GW: POST /api/v1/auth/login { email, password }
    GW->>Auth: Forward Login
    Auth-->>User: 200 OK { accessToken, refreshToken, expiresIn, user, mfaRequired: false }
    Note over User: Store accessToken in memory & refreshToken in secure storage

    User->>GW: GET /api/v1/bookings/user [Header: Authorization: Bearer <accessToken>]
    GW->>GW: Verify JWT & extract claims
    GW-->>User: 200 OK { data: PageResponse<BookingDto> }

    Note over User: Access token expires (15 mins)
    User->>GW: GET /api/v1/bookings/user [Expired Token]
    GW-->>User: 401 Unauthorized { error: { code: "UNAUTHORIZED" } }

    User->>GW: POST /api/v1/auth/refresh { refreshToken }
    GW->>Auth: Forward Refresh
    Auth-->>User: 200 OK { accessToken: "new_jwt", refreshToken: "new_refresh", expiresIn: 900000 }
    User->>GW: Re-attempt original request with new token
    GW-->>User: 200 OK
```

### MFA Flow (If Enabled on Account)
1. `POST /api/v1/auth/login` returns `200 OK` with `"mfaRequired": true`, `accessToken: null`, `mfaToken: "temp-session-token"`.
2. UI displays 6-digit TOTP input modal.
3. UI submits `POST /api/v1/auth/mfa/verify` with `{ mfaToken, code }`.
4. Response returns fully authorized `accessToken` + `refreshToken`.

---

## 4. Complete REST API Specification

---

### 1. Authentication & Session Security Service (`/api/v1/auth`)

#### 1.1 Register New Account
* **Endpoint:** `POST /api/v1/auth/register`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "email": "alex.morgan@example.com",
    "password": "SecurePassword123!",
    "fullName": "Alex Morgan",
    "phoneNumber": "+12025550199"
  }
  ```
* **Validation Rules:**
  - `email`: Required, valid email format
  - `password`: Required, minimum 8 characters
  - `fullName`: Required, length 2–100 chars
  - `phoneNumber`: Optional, regex `^\+?[1-9]\d{1,14}$` (E.164 format)
* **Response `201 Created`:**
  ```json
  {
    "success": true,
    "message": "Registration successful. Please check your email to verify your account.",
    "data": {
      "id": "usr_99f2e32a",
      "email": "alex.morgan@example.com",
      "fullName": "Alex Morgan",
      "phoneNumber": "+12025550199",
      "roles": ["ROLE_USER"],
      "status": "ACTIVE",
      "emailVerified": false,
      "mfaEnabled": false,
      "createdAt": "2026-08-19T10:00:00Z"
    }
  }
  ```

#### 1.2 Verify Email Address
* **Endpoint:** `GET /api/v1/auth/verify-email`
* **Auth:** Public
* **Query Parameters:** `token` (String, Required)
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Email verified successfully. You can now log in.",
    "data": null
  }
  ```

#### 1.3 User Login
* **Endpoint:** `POST /api/v1/auth/login`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "email": "alex.morgan@example.com",
    "password": "SecurePassword123!"
  }
  ```
* **Response `200 OK` (Standard):**
  ```json
  {
    "success": true,
    "message": "Login successful",
    "data": {
      "accessToken": "eyJhbGciOiJIUzUxMiIsIn...",
      "refreshToken": "ref_e829d10ac34...",
      "tokenType": "Bearer",
      "expiresIn": 900000,
      "mfaRequired": false,
      "mfaToken": null,
      "user": {
        "id": "usr_99f2e32a",
        "email": "alex.morgan@example.com",
        "fullName": "Alex Morgan",
        "roles": ["ROLE_USER"],
        "mfaEnabled": false
      }
    }
  }
  ```
* **Response `200 OK` (When MFA is Enabled):**
  ```json
  {
    "success": true,
    "message": "MFA verification required",
    "data": {
      "accessToken": null,
      "refreshToken": null,
      "tokenType": "Bearer",
      "expiresIn": null,
      "mfaRequired": true,
      "mfaToken": "mfa_temp_99a8b7c6...",
      "user": null
    }
  }
  ```

#### 1.4 MFA TOTP Verification
* **Endpoint:** `POST /api/v1/auth/mfa/verify`
* **Auth:** Public (Requires `mfaToken` from login response)
* **Request Body:**
  ```json
  {
    "mfaToken": "mfa_temp_99a8b7c6...",
    "code": "491823"
  }
  ```
* **Response `200 OK`:** Full `AuthResponse` with `accessToken` and `refreshToken`.

#### 1.5 Passwordless OTP Request
* **Endpoint:** `POST /api/v1/auth/otp/request`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "identifier": "alex.morgan@example.com",
    "channel": "EMAIL"
  }
  ```
  *(channel: `"EMAIL"` or `"SMS"`)*
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "OTP sent successfully",
    "data": { "referenceId": "otp_ref_3847a9" }
  }
  ```

#### 1.6 Passwordless OTP Verification & Login
* **Endpoint:** `POST /api/v1/auth/otp/verify`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "identifier": "alex.morgan@example.com",
    "otp": "719302"
  }
  ```
* **Response `200 OK`:** Full `AuthResponse` with tokens.

#### 1.7 Refresh Access Token
* **Endpoint:** `POST /api/v1/auth/refresh`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "refreshToken": "ref_e829d10ac34..."
  }
  ```
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Token refreshed successfully",
    "data": {
      "accessToken": "eyJhbGciOiJIUzUxMiIsIn...",
      "refreshToken": "ref_new_rotated_88b91...",
      "tokenType": "Bearer",
      "expiresIn": 900000,
      "mfaRequired": false,
      "user": { ... }
    }
  }
  ```

#### 1.8 Logout (Current Session)
* **Endpoint:** `POST /api/v1/auth/logout`
* **Auth:** Optional / Recommended
* **Request Body:**
  ```json
  {
    "refreshToken": "ref_e829d10ac34..."
  }
  ```
* **Response `200 OK`:** `{ "success": true, "message": "Logged out successfully", "data": null }`

#### 1.9 Logout All Devices
* **Endpoint:** `POST /api/v1/auth/logout-all`
* **Auth:** JWT Required
* **Response `200 OK`:** `{ "success": true, "message": "Logged out from all devices successfully", "data": null }`

#### 1.10 List Active User Sessions
* **Endpoint:** `GET /api/v1/auth/sessions`
* **Auth:** JWT Required
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Active sessions retrieved successfully",
    "data": [
      {
        "sessionId": "ses_44a3",
        "ipAddress": "192.168.1.10",
        "userAgent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)...",
        "createdAt": "2026-08-19T08:30:00Z",
        "lastActivity": "2026-08-19T12:00:00Z",
        "currentSession": true
      }
    ]
  }
  ```

#### 1.11 Revoke Specific Session
* **Endpoint:** `DELETE /api/v1/auth/sessions/{sessionId}`
* **Auth:** JWT Required
* **Response `200 OK`:** `{ "success": true, "message": "Session revoked successfully", "data": null }`

#### 1.12 Forgot Password Request
* **Endpoint:** `POST /api/v1/auth/forgot-password`
* **Auth:** Public
* **Request Body:** `{ "email": "alex.morgan@example.com" }`
* **Response `200 OK`:** `{ "success": true, "message": "If an account exists with that email, a password reset link has been sent." }`

#### 1.13 Reset Password with Token
* **Endpoint:** `POST /api/v1/auth/reset-password`
* **Auth:** Public
* **Request Body:**
  ```json
  {
    "token": "pwd_reset_tok_8941f...",
    "newPassword": "NewSecurePassword123!"
  }
  ```
* **Response `200 OK`:** `{ "success": true, "message": "Password reset successfully. Please log in with your new password." }`

#### 1.14 Initiate MFA Setup (QR Code)
* **Endpoint:** `POST /api/v1/auth/mfa/setup`
* **Auth:** JWT Required
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "MFA setup initiated. Scan QR code or enter secret in authenticator app.",
    "data": {
      "secret": "JBSWY3DPEHPK3PXP",
      "qrCodeUri": "otpauth://totp/RailConnect:alex.morgan@example.com?secret=JBSWY3DPEHPK3PXP&issuer=RailConnect"
    }
  }
  ```

#### 1.15 Confirm & Enable MFA
* **Endpoint:** `POST /api/v1/auth/mfa/confirm`
* **Auth:** JWT Required
* **Request Body:** `{ "totpCode": "592810" }`
* **Response `200 OK`:** Returns array of 8-character backup recovery codes:
  ```json
  {
    "success": true,
    "message": "MFA successfully enabled. Save your backup recovery codes securely.",
    "data": ["a1b2-c3d4", "e5f6-g7h8", "i9j0-k1l2", "m3n4-o5p6"]
  }
  ```

#### 1.16 Disable MFA
* **Endpoint:** `POST /api/v1/auth/mfa/disable`
* **Auth:** JWT Required
* **Request Body:** `{ "password": "SecurePassword123!", "code": "592810" }`
* **Response `200 OK`:** `{ "success": true, "message": "MFA disabled successfully", "data": null }`

---

### 2. User Profile & Saved Entity Management (`/api/v1/users`)

#### 2.1 Get User Profile by ID
* **Endpoint:** `GET /api/v1/users/{id}`
* **Auth:** JWT Required (Owner or Admin)
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "User profile retrieved successfully",
    "data": {
      "id": "usr_99f2e32a",
      "email": "alex.morgan@example.com",
      "fullName": "Alex Morgan",
      "phoneNumber": "+12025550199",
      "dateOfBirth": "1994-06-15",
      "gender": "FEMALE",
      "profilePictureUrl": "https://cdn.railconnect.io/avatars/usr_99f2e32a.png",
      "roles": ["ROLE_USER"],
      "status": "ACTIVE",
      "emailVerified": true,
      "phoneVerified": true,
      "mfaEnabled": true,
      "createdAt": "2026-08-19T10:00:00Z"
    }
  }
  ```

#### 2.2 Update User Profile
* **Endpoint:** `PUT /api/v1/users/{id}`
* **Auth:** JWT Required (Owner or Admin)
* **Request Body:**
  ```json
  {
    "fullName": "Alex Morgan-Vance",
    "phoneNumber": "+12025550199",
    "dateOfBirth": "1994-06-15",
    "gender": "FEMALE"
  }
  ```
* **Response `200 OK`:** Returns updated `UserDto`.

#### 2.3 Update Profile Picture URL
* **Endpoint:** `POST /api/v1/users/{id}/profile-picture`
* **Auth:** JWT Required (Owner or Admin)
* **Request Body:** `{ "profilePictureUrl": "https://cdn.railconnect.io/avatars/new_pic.png" }`
* **Response `200 OK`:** Returns updated `UserDto`.

#### 2.4 Saved Passengers Management
* **Base Path:** `/api/v1/users/{userId}/passengers`
* **Auth:** JWT Required (Owner or Admin)

| Method | Subpath | Description | Request Body |
| :--- | :--- | :--- | :--- |
| `GET` | `/` | List all saved passengers for booking auto-fill | `None` |
| `POST` | `/` | Add new saved passenger | `CreatePassengerRequest` |
| `GET` | `/{passengerId}` | Get single saved passenger details | `None` |
| `PUT` | `/{passengerId}` | Update saved passenger details | `CreatePassengerRequest` |
| `DELETE` | `/{passengerId}` | Remove saved passenger | `None` |

* **`CreatePassengerRequest` Schema:**
  ```json
  {
    "fullName": "Samantha Vance",
    "age": 28,
    "gender": "FEMALE",
    "berthPreference": "LOWER",
    "foodPreference": "VEG"
  }
  ```
  *(berthPreference: `LOWER`, `MIDDLE`, `UPPER`, `SIDE_LOWER`, `SIDE_UPPER`, `WINDOW`, `NO_PREFERENCE`)*  
  *(gender: `MALE`, `FEMALE`, `TRANSGENDER`)*  
  *(foodPreference: `VEG`, `NON_VEG`, `JAIN`, `NONE`)*

#### 2.5 Saved Addresses Management
* **Base Path:** `/api/v1/users/{userId}/addresses`
* **Auth:** JWT Required (Owner or Admin)

| Method | Subpath | Description | Request Body |
| :--- | :--- | :--- | :--- |
| `GET` | `/` | List all saved addresses | `None` |
| `POST` | `/` | Add new address (Billing / Home) | `CreateAddressRequest` |
| `GET` | `/{addressId}` | Get address by ID | `None` |
| `PUT` | `/{addressId}` | Update address | `CreateAddressRequest` |
| `DELETE` | `/{addressId}` | Remove address | `None` |

* **`CreateAddressRequest` Schema:**
  ```json
  {
    "addressType": "HOME",
    "line1": "452 Metro Boulevard, Suite 10",
    "line2": "Near Central Park",
    "city": "Mumbai",
    "state": "Maharashtra",
    "postalCode": "400001",
    "country": "India",
    "isDefault": true
  }
  ```

#### 2.6 Emergency Contacts Management
* **Base Path:** `/api/v1/users/{userId}/emergency-contacts`
* **Auth:** JWT Required (Owner or Admin)

| Method | Subpath | Description | Request Body |
| :--- | :--- | :--- | :--- |
| `GET` | `/` | List all emergency contacts | `None` |
| `POST` | `/` | Add emergency contact | `CreateEmergencyContactRequest` |
| `GET` | `/{contactId}` | Get contact details | `None` |
| `DELETE` | `/{contactId}` | Remove contact | `None` |

* **`CreateEmergencyContactRequest` Schema:**
  ```json
  {
    "name": "Robert Morgan",
    "relationship": "FATHER",
    "phoneNumber": "+919876543210",
    "email": "robert.morgan@example.com"
  }
  ```

#### 2.7 User Travel & Notification Preferences
* **Endpoint:** `GET /api/v1/users/{userId}/preferences` & `PUT /api/v1/users/{userId}/preferences`
* **Auth:** JWT Required (Owner or Admin)
* **Request Body (PUT):**
  ```json
  {
    "preferredClass": "2A",
    "preferredBerth": "LOWER",
    "preferredMeal": "VEG",
    "emailNotifications": true,
    "smsNotifications": true,
    "whatsappNotifications": true,
    "promotionalNotifications": false
  }
  ```

---

### 3. Train Catalog, Stations & Inventory Service (`/api/v1/*`)

#### 3.1 Search Trains
* **Endpoint:** `GET /api/v1/trains`
* **Auth:** Public
* **Query Parameters:**
  - `origin`: Station Code (e.g. `NDLS`) — **Required**
  - `destination`: Station Code (e.g. `MMCT`) — **Required**
  - `travelDate`: Format `YYYY-MM-DD` (e.g. `2026-09-01`) — **Required**
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Trains searched successfully",
    "data": [
      {
        "trainId": "trn_12952",
        "trainNumber": "12952",
        "trainName": "Mumbai Rajdhani Express",
        "trainType": "RAJDHANI",
        "originStationCode": "NDLS",
        "originStationName": "New Delhi",
        "destinationStationCode": "MMCT",
        "destinationStationName": "Mumbai Central",
        "departureTime": "16:55:00",
        "arrivalTime": "08:35:00",
        "durationMinutes": 940,
        "availableClasses": ["1A", "2A", "3A", "3E"],
        "classAvailabilities": [
          {
            "travelClass": "3A",
            "availableSeats": 42,
            "racSeats": 0,
            "waitlistCount": 0,
            "status": "AVAILABLE",
            "fare": 2450.00
          },
          {
            "travelClass": "2A",
            "availableSeats": 0,
            "racSeats": 8,
            "waitlistCount": 0,
            "status": "RAC",
            "fare": 3480.00
          }
        ]
      }
    ]
  }
  ```

#### 3.2 Get Train Details by Number
* **Endpoint:** `GET /api/v1/trains/number/{trainNumber}`
* **Auth:** Public
* **Response `200 OK`:** Returns full `TrainDto` including coach composition and operating days.

#### 3.3 Get Train Full Schedule / Route Station Stops
* **Endpoint:** `GET /api/v1/trains/{id}/schedule`
* **Auth:** Public
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Train schedule retrieved successfully",
    "data": [
      {
        "stationCode": "NDLS",
        "stationName": "New Delhi",
        "stopNumber": 1,
        "arrivalTime": null,
        "departureTime": "16:55:00",
        "haltMinutes": 0,
        "distanceKm": 0,
        "dayNumber": 1
      },
      {
        "stationCode": "KOTA",
        "stationName": "Kota Junction",
        "stopNumber": 2,
        "arrivalTime": "21:30:00",
        "departureTime": "21:40:00",
        "haltMinutes": 10,
        "distanceKm": 465,
        "dayNumber": 1
      }
    ]
  }
  ```

#### 3.4 Stations Autocomplete / Lookup
* **Endpoint:** `GET /api/v1/stations`
* **Auth:** Public
* **Query Parameters:** `city` (Optional search filter)
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Stations retrieved successfully",
    "data": [
      {
        "code": "NDLS",
        "name": "New Delhi Railway Station",
        "city": "New Delhi",
        "state": "Delhi",
        "zone": "NR",
        "latitude": 28.6429,
        "longitude": 77.2195
      }
    ]
  }
  ```

#### 3.5 Real-time Seat Availability Check
* **Endpoint:** `GET /api/v1/availability`
* **Auth:** Public
* **Query Parameters:**
  - `trainId`: String (Required)
  - `travelDate`: `YYYY-MM-DD` (Required)
  - `travelClass`: String (e.g. `3A`, `2A`, `1A`, `SL`) (Required)
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Seat availability retrieved successfully",
    "data": {
      "trainId": "trn_12952",
      "travelDate": "2026-09-01",
      "travelClass": "3A",
      "totalCapacity": 360,
      "availableSeats": 24,
      "racAvailable": 0,
      "waitlistCount": 0,
      "status": "AVAILABLE",
      "baseFare": 2100.00,
      "dynamicFare": 2450.00
    }
  }
  ```

#### 3.6 Hold Seats (Temporary 10-Minute Reservation During Checkout)
* **Endpoint:** `POST /api/v1/inventory/hold`
* **Auth:** Public / Client Session
* **Request Body:**
  ```json
  {
    "trainId": "trn_12952",
    "travelDate": "2026-09-01",
    "travelClass": "3A",
    "seatCount": 2,
    "quota": "GENERAL"
  }
  ```
* **Response `201 Created`:**
  ```json
  {
    "success": true,
    "message": "Seats held successfully",
    "data": {
      "holdReference": "HLD-981240-X19",
      "trainId": "trn_12952",
      "travelDate": "2026-09-01",
      "travelClass": "3A",
      "seatCount": 2,
      "expiresAt": "2026-08-19T12:10:00Z"
    }
  }
  ```

#### 3.7 Release Seat Hold (User Aborts Checkout)
* **Endpoint:** `DELETE /api/v1/inventory/hold/{holdReference}`
* **Auth:** Public / Client Session
* **Response `200 OK`:** `{ "success": true, "message": "Seat hold released successfully", "data": null }`

#### 3.8 Live PNR Waitlist / RAC Position Inquiry
* **Endpoint:** `GET /api/v1/waitlist/{pnr}` & `GET /api/v1/rac/{pnr}`
* **Auth:** Public
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Waitlist status retrieved successfully",
    "data": {
      "pnr": "4820193850",
      "bookingStatus": "WL/14",
      "currentStatus": "WL/2",
      "confirmationProbability": 0.88,
      "probabilityDescription": "High Chance of Confirmation"
    }
  }
  ```

---

### 4. Booking & PNR Reservation Service (`/api/v1/bookings`)

#### 4.1 Initiate / Create Ticket Booking
* **Endpoint:** `POST /api/v1/bookings`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "trainId": "trn_12952",
    "trainNumber": "12952",
    "trainName": "Mumbai Rajdhani Express",
    "originStationCode": "NDLS",
    "destinationStationCode": "MMCT",
    "travelDate": "2026-09-01",
    "travelClass": "3A",
    "quota": "GENERAL",
    "totalFare": 4900.00,
    "passengers": [
      {
        "fullName": "Alex Morgan",
        "age": 30,
        "gender": "FEMALE",
        "berthPreference": "LOWER"
      },
      {
        "fullName": "Samantha Vance",
        "age": 28,
        "gender": "FEMALE",
        "berthPreference": "SIDE_LOWER"
      }
    ]
  }
  ```
* **Validation Rules:**
  - `passengers`: Minimum 1, Maximum 6 (4 for Tatkal quota)
  - `totalFare`: Required positive number
  - `travelDate`: Cannot be in the past
* **Response `201 Created`:**
  ```json
  {
    "success": true,
    "message": "Booking initiated successfully",
    "data": {
      "id": "bkg_0019fa8e",
      "pnr": "4820193850",
      "userId": "usr_99f2e32a",
      "trainNumber": "12952",
      "trainName": "Mumbai Rajdhani Express",
      "originStationCode": "NDLS",
      "destinationStationCode": "MMCT",
      "travelDate": "2026-09-01",
      "travelClass": "3A",
      "quota": "GENERAL",
      "totalFare": 4900.00,
      "status": "PENDING_PAYMENT",
      "passengers": [
        {
          "id": "pas_1",
          "fullName": "Alex Morgan",
          "age": 30,
          "gender": "FEMALE",
          "berthPreference": "LOWER",
          "allocatedCoach": "B3",
          "allocatedSeatNumber": "21",
          "allocatedBerth": "LOWER",
          "bookingStatus": "CNF"
        }
      ],
      "createdAt": "2026-08-19T12:00:00Z"
    }
  }
  ```

#### 4.2 Query PNR Status
* **Endpoint:** `GET /api/v1/bookings/pnr/{pnr}`
* **Auth:** Public / JWT
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "PNR status retrieved successfully",
    "data": {
      "pnr": "4820193850",
      "trainNumber": "12952",
      "trainName": "Mumbai Rajdhani Express",
      "travelDate": "2026-09-01",
      "originStation": "NDLS",
      "destinationStation": "MMCT",
      "overallStatus": "CONFIRMED",
      "chartStatus": "CHART_NOT_PREPARED",
      "passengers": [
        {
          "passengerName": "Alex Morgan",
          "bookingStatus": "CNF",
          "currentStatus": "CNF / B3 / 21 / LB"
        }
      ]
    }
  }
  ```

#### 4.3 Get User Bookings List (Paginated)
* **Endpoint:** `GET /api/v1/bookings/user`
* **Auth:** JWT Required
* **Query Parameters:**
  - `page`: Integer (Default: `0`)
  - `size`: Integer (Default: `10`)
* **Response `200 OK`:** Returns `PageResponse<BookingDto>`.

#### 4.4 Cancel Booking (Full or Partial)
* **Endpoint:** `POST /api/v1/bookings/{pnr}/cancel`
* **Auth:** JWT Required (Owner)
* **Request Body (Optional):**
  ```json
  {
    "reason": "Travel plan altered",
    "passengerIds": ["pas_1"]
  }
  ```
  *(If `passengerIds` is omitted, the entire ticket is cancelled)*
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Booking cancelled successfully",
    "data": {
      "cancellationId": "cnl_883a90",
      "pnr": "4820193850",
      "cancellationStatus": "CANCELLED",
      "cancellationCharge": 240.00,
      "refundAmount": 4660.00,
      "cancelledAt": "2026-08-19T12:05:00Z"
    }
  }
  ```

---

### 5. Payment, Refund & Gateway Service (`/api/v1/payments`)

#### 5.1 Initiate Payment Order
* **Endpoint:** `POST /api/v1/payments/initiate`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "bookingId": "bkg_0019fa8e",
    "pnr": "4820193850",
    "amount": 4900.00,
    "currency": "INR",
    "paymentGateway": "RAZORPAY",
    "idempotencyKey": "idem_9918239102"
  }
  ```
  *(paymentGateway: `RAZORPAY`, `STRIPE`, `MOCK`)*
* **Response `201 Created`:**
  ```json
  {
    "success": true,
    "message": "Payment initiated successfully",
    "data": {
      "paymentId": "pay_internal_001",
      "gatewayOrderId": "order_EK53Ju48x01",
      "amount": 4900.00,
      "currency": "INR",
      "paymentGateway": "RAZORPAY",
      "gatewayKey": "rzp_test_YourKeyHere"
    }
  }
  ```

#### 5.2 Verify Payment & Gateway Signature
* **Endpoint:** `POST /api/v1/payments/verify`
* **Auth:** JWT Required
* **Request Body (Razorpay Example):**
  ```json
  {
    "paymentId": "pay_internal_001",
    "gatewayPaymentId": "pay_29QQoUBi66xm2f",
    "gatewaySignature": "9ef520abb04584142fec093cb77f0885d1aa610902a..."
  }
  ```
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Payment verified successfully",
    "data": {
      "id": "pay_internal_001",
      "bookingId": "bkg_0019fa8e",
      "pnr": "4820193850",
      "amount": 4900.00,
      "status": "SUCCESS",
      "gatewayPaymentId": "pay_29QQoUBi66xm2f",
      "paymentMethod": "UPI",
      "completedAt": "2026-08-19T12:02:15Z"
    }
  }
  ```

#### 5.3 Process Refund Request
* **Endpoint:** `POST /api/v1/payments/refund`
* **Auth:** JWT Required (Owner or Admin)
* **Request Body:**
  ```json
  {
    "paymentId": "pay_internal_001",
    "amount": 4660.00,
    "reason": "Ticket Cancellation Refund"
  }
  ```
* **Response `200 OK`:** Returns `RefundDto` with refund tracking ID and status.

---

### 6. Notification & Device Token Service (`/api/v1/notifications`)

#### 6.1 Get User Notification Inbox (Paginated)
* **Endpoint:** `GET /api/v1/notifications/inbox`
* **Auth:** JWT Required
* **Query Parameters:** `page` (Default: 0), `size` (Default: 10)
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Inbox retrieved successfully",
    "data": {
      "content": [
        {
          "id": "notif_99812",
          "userId": "usr_99f2e32a",
          "title": "Booking Confirmed: PNR 4820193850",
          "message": "Your trip on Mumbai Rajdhani Express is confirmed for 01-Sep-2026.",
          "channel": "IN_APP",
          "status": "DELIVERED",
          "read": false,
          "metadata": { "pnr": "4820193850", "bookingId": "bkg_0019fa8e" },
          "createdAt": "2026-08-19T12:02:16Z"
        }
      ],
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  }
  ```

#### 6.2 Mark Notification as Read
* **Endpoint:** `PUT /api/v1/notifications/{id}/read`
* **Auth:** JWT Required
* **Response `200 OK`:** `{ "success": true, "message": "Notification marked as read", "data": null }`

#### 6.3 Register Mobile Push / FCM / WebPush Device Token
* **Endpoint:** `POST /api/v1/notifications/device-token`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "deviceToken": "fcm_eXk82n_19a...",
    "deviceType": "WEB_PUSH"
  }
  ```
  *(deviceType: `IOS`, `ANDROID`, `WEB_PUSH`)*
* **Response `200 OK`:** `{ "success": true, "message": "Device token registered successfully", "data": null }`

---

### 7. Feedback & Review Service (`/api/v1/feedback`)

#### 7.1 Submit Train Journey Review
* **Endpoint:** `POST /api/v1/feedback`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "trainId": "trn_12952",
    "pnr": "4820193850",
    "cleanlinessRating": 5,
    "punctualityRating": 5,
    "foodRating": 4,
    "staffRating": 5,
    "overallRating": 5,
    "comment": "Exceptional travel experience. Punctual departure and spotless coaches!"
  }
  ```
* **Validation Rules:** All rating numbers must be integers between `1` and `5`.
* **Response `201 Created`:** Returns `ReviewDto`.

#### 7.2 Get Train Rating Summary Breakdown
* **Endpoint:** `GET /api/v1/feedback/train/{trainId}/ratings`
* **Auth:** Public
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Train rating summary retrieved successfully",
    "data": {
      "trainId": "trn_12952",
      "averageOverallRating": 4.8,
      "averageCleanliness": 4.9,
      "averagePunctuality": 4.7,
      "averageFood": 4.5,
      "averageStaff": 4.8,
      "totalReviewsCount": 1284
    }
  }
  ```

---

### 8. AI Concierge & Predictive Insights Service (`/api/v1/ai`)

#### 8.1 AI Rail Concierge Chat Assistant
* **Endpoint:** `POST /api/v1/ai/chat`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "message": "What is the best train from Delhi to Mumbai leaving tomorrow evening?",
    "sessionId": "chat_session_8812"
  }
  ```
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "AI Concierge response generated successfully",
    "data": {
      "sessionId": "chat_session_8812",
      "reply": "The best option is the **12952 Mumbai Rajdhani Express** departing New Delhi at 16:55 and arriving in Mumbai Central at 08:35 next morning. Currently, 3A has 24 confirmed seats available.",
      "suggestedActions": [
        { "title": "Book Rajdhani Express", "action": "NAVIGATE_BOOKING", "params": { "trainNumber": "12952" } },
        { "title": "Check Tejas Rajdhani", "action": "SEARCH_TRAIN", "params": { "trainNumber": "12954" } }
      ]
    }
  }
  ```

#### 8.2 Personalized Travel Recommendations
* **Endpoint:** `GET /api/v1/ai/recommendations`
* **Auth:** JWT Required
* **Response `200 OK`:** Returns list of AI-curated weekend getaways, routes, and seasonal deals matching past travel history.

#### 8.3 Dynamic Fare & Demand Pricing Predictor
* **Endpoint:** `POST /api/v1/ai/predict/price`
* **Auth:** JWT Required
* **Request Body:**
  ```json
  {
    "trainId": "trn_12952",
    "travelDate": "2026-09-15",
    "travelClass": "3A"
  }
  ```
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Dynamic pricing predicted successfully",
    "data": {
      "currentFare": 2450.00,
      "predictedFareTrend": "RISING",
      "predictedFareIn7Days": 2890.00,
      "recommendedAction": "BOOK_NOW_BEST_PRICE",
      "demandFactor": 1.35
    }
  }
  ```

#### 8.4 Train Delay & Punctuality Predictor
* **Endpoint:** `GET /api/v1/ai/predict/delay`
* **Auth:** JWT Required
* **Query Parameters:** `trainNumber=12952&origin=NDLS&destination=MMCT`
* **Response `200 OK`:**
  ```json
  {
    "success": true,
    "message": "Delay prediction generated successfully",
    "data": {
      "trainNumber": "12952",
      "estimatedDelayMinutes": 5,
      "onTimeProbability": 0.94,
      "historicalPunctualityPercent": 96.2,
      "riskFactors": ["Light fog near Kota junction"]
    }
  }
  ```

#### 8.5 Operations & Analytics Dashboard
* **Endpoint:** `GET /api/v1/ai/analytics/dashboard`
* **Auth:** JWT Required (Role: `ROLE_ADMIN`)
* **Response `200 OK`:** Returns aggregated system KPI metrics (Occupancy rate, on-time performance, revenue trends).

---

## 5. Real-Time WebSocket & STOMP Integration

The backend provides a unified, enterprise **STOMP over WebSocket** broker hosted at:
- **Direct WebSocket Endpoint:** `ws://localhost:4000/ws-notify`
- **SockJS Fallback Endpoint:** `http://localhost:4000/ws-notify`

### Connection Handshake & Authentication

When the frontend initiates the STOMP connection, it **MUST** include the JWT access token in the STOMP `CONNECT` frame:

```stomp
CONNECT
accept-version:1.2,1.1,1.0
heart-beat:10000,10000
Authorization:Bearer eyJhbGciOiJIUzUxMiIsIn...
token:eyJhbGciOiJIUzUxMiIsIn...

^@
```

> [!TIP]
> The backend `WebSocketAuthChannelInterceptor` checks:
> 1. Native header `Authorization: Bearer <token>`
> 2. Native header `token: <token>` or `X-Auth-Token: <token>`
> 3. Handshake query parameter: `ws://localhost:4000/ws-notify?token=<token>`

---

### Subscription Channels Reference

| Destination URI | Scope | Description | Sample Payload Type |
| :--- | :---: | :--- | :--- |
| `/user/queue/notifications` | **Private** | Real-time user inbox notifications & alerts | `NotificationDto` |
| `/user/queue/bookings` | **Private** | Live PNR confirmations, seat allocations, cancellation events | `BookingDto` |
| `/user/queue/payments` | **Private** | Payment webhook status updates & refund receipts | `PaymentDto` |
| `/user/queue/insights` | **Private** | Personalized AI price drop alerts & schedule change warnings | `RealtimePushMessage` |
| `/topic/announcements` | **Public** | Platform-wide service advisories & maintenance alerts | `RealtimePushMessage` |
| `/topic/alerts` | **Public** | Urgent disruption alerts, weather warnings | `RealtimePushMessage` |
| `/topic/train-updates` | **Public** | Real-time running status updates across all trains | `RealtimePushMessage` |
| `/topic/trains/{trainNumber}` | **Public** | Specific train live location, next station ETA & delay minutes | `TrainLiveStatusMessage` |
| `/topic/insights` | **Public** | Global trending routes & fare deals broadcast | `RealtimePushMessage` |

---

### Payload Formats & Events

#### Private User Notification Payload (`/user/queue/notifications`)
```json
{
  "id": "notif_99812",
  "userId": "usr_99f2e32a",
  "title": "Payment Confirmed for PNR 4820193850",
  "message": "Your seat B3/21 is confirmed. Have a safe journey!",
  "channel": "IN_APP",
  "status": "DELIVERED",
  "read": false,
  "metadata": {
    "pnr": "4820193850",
    "bookingId": "bkg_0019fa8e"
  },
  "createdAt": "2026-08-19T12:02:16Z"
}
```

#### Realtime Announcement / Alert Payload (`/topic/announcements`, `/topic/alerts`)
```json
{
  "id": "push_88190",
  "eventType": "ALERT",
  "title": "Platform Change Notice: NDLS",
  "message": "Train 12952 will now depart from Platform 3 instead of Platform 1.",
  "timestamp": "2026-08-19T12:15:00Z",
  "data": {
    "trainNumber": "12952",
    "newPlatform": "3",
    "stationCode": "NDLS"
  }
}
```

---

### Production TypeScript WebSocket Client Implementation

Use `@stomp/stompjs` and `sockjs-client` in your React/Vue/Angular frontend:

```bash
npm install @stomp/stompjs sockjs-client
npm install --save-dev @types/sockjs-client
```

```typescript
// src/services/websocket.service.ts
import { Client, IMessage, StompSubscription } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export interface RealtimeMessage<T = any> {
  id: string;
  eventType: string;
  title: string;
  message: string;
  timestamp: string;
  data?: T;
}

class RailConnectWebSocketService {
  private client: Client | null = null;
  private subscriptions: Map<string, StompSubscription> = new Map();

  public connect(accessToken: string, onConnected?: () => void): void {
    if (this.client && this.client.active) {
      return;
    }

    this.client = new Client({
      // 1. SockJS factory for robust fallback across all proxy environments
      webSocketFactory: () => new SockJS('http://localhost:4000/ws-notify'),
      
      // 2. STOMP CONNECT frame authentication headers
      connectHeaders: {
        Authorization: `Bearer ${accessToken}`,
        token: accessToken,
      },

      debug: (msg: string) => {
        if (process.env.NODE_ENV === 'development') {
          console.debug('[STOMP]:', msg);
        }
      },

      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,

      onConnect: () => {
        console.log('>> [WS] Successfully connected to RailConnect STOMP Broker');
        if (onConnected) onConnected();
      },

      onStompError: (frame) => {
        console.error('>> [WS ERROR] Broker reported error:', frame.headers['message'], frame.body);
      },

      onWebSocketClose: () => {
        console.warn('>> [WS WARN] Connection closed. Auto-reconnecting...');
      },
    });

    this.client.activate();
  }

  /**
   * Subscribe to Private User Notifications (/user/queue/notifications)
   */
  public subscribeToUserNotifications(callback: (notification: any) => void): string {
    return this.subscribe('/user/queue/notifications', callback);
  }

  /**
   * Subscribe to Live Train Updates (/topic/trains/{trainNumber})
   */
  public subscribeToTrain(trainNumber: string, callback: (update: any) => void): string {
    return this.subscribe(`/topic/trains/${trainNumber}`, callback);
  }

  /**
   * Subscribe to System Alerts (/topic/alerts)
   */
  public subscribeToAlerts(callback: (alert: RealtimeMessage) => void): string {
    return this.subscribe('/topic/alerts', callback);
  }

  /**
   * Generic subscription helper
   */
  public subscribe<T>(destination: string, callback: (payload: T) => void): string {
    if (!this.client || !this.client.connected) {
      throw new Error(`Cannot subscribe to ${destination}: WebSocket client is not connected.`);
    }

    const sub = this.client.subscribe(destination, (message: IMessage) => {
      try {
        const parsed = JSON.parse(message.body) as T;
        callback(parsed);
      } catch (err) {
        console.error(`Failed to parse WebSocket message from ${destination}:`, err);
      }
    });

    const subId = `${destination}_${Date.now()}`;
    this.subscriptions.set(subId, sub);
    return subId;
  }

  public unsubscribe(subId: string): void {
    const sub = this.subscriptions.get(subId);
    if (sub) {
      sub.unsubscribe();
      this.subscriptions.delete(subId);
    }
  }

  public disconnect(): void {
    if (this.client) {
      this.subscriptions.forEach((sub) => sub.unsubscribe());
      this.subscriptions.clear();
      this.client.deactivate();
      this.client = null;
      console.log('>> [WS] Disconnected');
    }
  }
}

export const wsService = new RailConnectWebSocketService();
```

---

## 6. Frontend Client Architecture Blueprint

### Axios HTTP Client with Automatic Token Refresh & Tracing

```typescript
// src/services/api.client.ts
import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

const BASE_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:4000';

export interface ApiResponse<T = any> {
  success: boolean;
  message: string | null;
  data: T;
  error: {
    code: string;
    message: string;
    details?: string[];
    timestamp: string;
  } | null;
  timestamp: string;
  correlationId: string;
}

export const apiClient = axios.create({
  baseURL: BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

// Helper to generate UUIDv4 for correlation tracing
function generateUUID(): string {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

// 1. Request Interceptor: Attach JWT Token & Tracing Header
apiClient.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = localStorage.getItem('access_token');
    if (token && config.headers) {
      config.headers.Authorization = `Bearer ${token}`;
    }

    if (config.headers && !config.headers['X-Correlation-Id']) {
      config.headers['X-Correlation-Id'] = generateUUID();
    }

    return config;
  },
  (error) => Promise.reject(error)
);

// 2. Response Interceptor: Seamless Auto-Refresh on 401 Unauthorized
let isRefreshing = false;
let failedQueue: Array<{ resolve: (token: string) => void; reject: (err: any) => void }> = [];

const processQueue = (error: any, token: string | null = null) => {
  failedQueue.forEach((prom) => {
    if (error) {
      prom.reject(error);
    } else {
      prom.resolve(token!);
    }
  });
  failedQueue = [];
};

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse>) => {
    const originalRequest = error.config as InternalAxiosRequestConfig & { _retry?: boolean };

    if (error.response?.status === 401 && !originalRequest._retry) {
      // Ignore 401 on login/refresh endpoints to avoid infinite loops
      if (originalRequest.url?.includes('/api/v1/auth/login') || originalRequest.url?.includes('/api/v1/auth/refresh')) {
        return Promise.reject(error);
      }

      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          failedQueue.push({ resolve, reject });
        })
          .then((token) => {
            originalRequest.headers.Authorization = `Bearer ${token}`;
            return apiClient(originalRequest);
          })
          .catch((err) => Promise.reject(err));
      }

      originalRequest._retry = true;
      isRefreshing = true;

      const refreshToken = localStorage.getItem('refresh_token');
      if (!refreshToken) {
        localStorage.clear();
        window.location.href = '/login?session_expired=true';
        return Promise.reject(error);
      }

      try {
        const { data } = await axios.post<ApiResponse<{ accessToken: string; refreshToken: string }>>(
          `${BASE_URL}/api/v1/auth/refresh`,
          { refreshToken }
        );

        const newAccessToken = data.data.accessToken;
        const newRefreshToken = data.data.refreshToken;

        localStorage.setItem('access_token', newAccessToken);
        localStorage.setItem('refresh_token', newRefreshToken);

        apiClient.defaults.headers.common.Authorization = `Bearer ${newAccessToken}`;
        processQueue(null, newAccessToken);

        originalRequest.headers.Authorization = `Bearer ${newAccessToken}`;
        return apiClient(originalRequest);
      } catch (refreshErr) {
        processQueue(refreshErr, null);
        localStorage.clear();
        window.location.href = '/login?session_expired=true';
        return Promise.reject(refreshErr);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  }
);
```

---

### Core TypeScript Data Contracts

```typescript
// src/types/railconnect.types.ts

export type TravelClass = '1A' | '2A' | '3A' | '3E' | 'SL' | 'CC' | 'EC' | '2S';
export type QuotaType = 'GENERAL' | 'TATKAL' | 'LADIES' | 'SENIOR_CITIZEN' | 'PREMIUM_TATKAL';
export type BerthType = 'LOWER' | 'MIDDLE' | 'UPPER' | 'SIDE_LOWER' | 'SIDE_UPPER' | 'WINDOW' | 'NO_PREFERENCE';
export type BookingStatus = 'PENDING_PAYMENT' | 'CONFIRMED' | 'RAC' | 'WAITLISTED' | 'CANCELLED' | 'REFUNDED';

export interface UserProfile {
  id: string;
  email: string;
  fullName: string;
  phoneNumber?: string;
  dateOfBirth?: string;
  gender?: 'MALE' | 'FEMALE' | 'TRANSGENDER';
  profilePictureUrl?: string;
  roles: string[];
  status: 'ACTIVE' | 'SUSPENDED' | 'PENDING_VERIFICATION';
  emailVerified: boolean;
  mfaEnabled: boolean;
}

export interface TrainSearchResult {
  trainId: string;
  trainNumber: string;
  trainName: string;
  trainType: string;
  originStationCode: string;
  originStationName: string;
  destinationStationCode: string;
  destinationStationName: string;
  departureTime: string;
  arrivalTime: string;
  durationMinutes: number;
  availableClasses: TravelClass[];
  classAvailabilities: Array<{
    travelClass: TravelClass;
    availableSeats: number;
    racSeats: number;
    waitlistCount: number;
    status: 'AVAILABLE' | 'RAC' | 'WL' | 'REGRET';
    fare: number;
  }>;
}

export interface BookingPassenger {
  id?: string;
  fullName: string;
  age: number;
  gender: 'MALE' | 'FEMALE' | 'TRANSGENDER';
  berthPreference?: BerthType;
  allocatedCoach?: string;
  allocatedSeatNumber?: string;
  allocatedBerth?: BerthType;
  bookingStatus?: string;
}

export interface Booking {
  id: string;
  pnr: string;
  userId: string;
  trainNumber: string;
  trainName: string;
  originStationCode: string;
  destinationStationCode: string;
  travelDate: string;
  travelClass: TravelClass;
  quota: QuotaType;
  totalFare: number;
  status: BookingStatus;
  passengers: BookingPassenger[];
  createdAt: string;
}

export interface PaymentInitiationResult {
  paymentId: string;
  gatewayOrderId: string;
  amount: number;
  currency: string;
  paymentGateway: 'RAZORPAY' | 'STRIPE' | 'MOCK';
  gatewayKey: string;
}
```

---

### Form Validations & Constraints Reference

| Form / Field | Validation Pattern | Backend Constraint | UI Error Text |
| :--- | :--- | :--- | :--- |
| **Email** | Valid RFC 5322 email | `@NotBlank`, `@Email` | *"Please enter a valid email address."* |
| **Password** | Min 8 chars, 1 uppercase, 1 number, 1 special char | `@NotBlank`, Min 8 chars | *"Password must be at least 8 characters with numbers and symbols."* |
| **Phone Number** | Regex: `^\+?[1-9]\d{1,14}$` | `@Pattern` | *"Phone must be a valid number with country code (e.g. +919876543210)."* |
| **Passenger Name** | Length: 2 to 100 chars, alphabets & spaces | `@NotBlank`, `@Size(min=2, max=100)` | *"Passenger full name must be between 2 and 100 characters."* |
| **Passenger Age** | Integer: 1 to 120 | `@Min(1)`, `@Max(120)` | *"Age must be between 1 and 120."* |
| **Travel Date** | ISO Date `YYYY-MM-DD` | Future date >= Today | *"Travel date cannot be in the past."* |
| **Booking Passengers**| Array length: 1 to 6 (Tatkal: 1 to 4) | `@NotEmpty`, `@Size(max=6)` | *"A booking must have between 1 and 6 passengers."* |
| **Review Rating** | Integer: 1 to 5 | `@Min(1)`, `@Max(5)` | *"Rating must be between 1 and 5 stars."* |

---

## 7. Quick Smoke Test Verification Checklist

To verify that the frontend has integrated all APIs correctly, complete the following test suite:

- [ ] **Auth Flow:** Register new account $\rightarrow$ Login $\rightarrow$ Save JWT $\rightarrow$ Request profile $\rightarrow$ Verify profile headers.
- [ ] **Search & Availability:** Search trains (`NDLS` to `MMCT`) $\rightarrow$ Render train list $\rightarrow$ Check real-time seat availability for `3A`.
- [ ] **Seat Hold & Booking:** Hold seat $\rightarrow$ Submit booking request $\rightarrow$ Receive `bkg_` ID and PNR.
- [ ] **Payment Integration:** Initiate payment order $\rightarrow$ Complete gateway simulation $\rightarrow$ Verify payment $\rightarrow$ Booking status changes to `CONFIRMED`.
- [ ] **WebSocket Live Updates:** Open connection $\rightarrow$ Subscribe to `/user/queue/notifications` and `/topic/alerts` $\rightarrow$ Trigger booking/broadcast and confirm instant UI toast notification.
- [ ] **Token Expiry Simulation:** Set access token to expired string $\rightarrow$ Trigger API call $\rightarrow$ Confirm Axios interceptor executes `POST /api/v1/auth/refresh` without user interruption.
