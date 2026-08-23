# RailConnect Role-Based Access Control (RBAC) Specification

## 1. Overview & Architectural Principles

RailConnect implements an enterprise-grade, two-tier **Defense-in-Depth Role-Based Access Control (RBAC)** architecture across all 9 distributed microservices.

### Core Security Guarantees:
1. **Unrestricted Superuser (`ROLE_ADMIN` & `ROLE_SYSTEM`)**:
   - `ROLE_ADMIN` and `ROLE_SYSTEM` possess supreme operational authority and can access **100% of all endpoints** across all services without restriction.
2. **Edge Authentication & Sanitization (Tier 1)**:
   - The **API Gateway** validates the HS512 cryptographic signature, strips forged client identity headers, and injects verified claims (`X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-Mfa-Verified`) into downstream request headers.
3. **Declarative Aspect Enforcement (Tier 2)**:
   - Microservices ingest claims via `UserContextFilter` into thread-local `UserContext`.
   - Methods annotated with `@RequireRoles(...)`, `@RequireAdmin`, or `@RequireAuthenticated` are automatically guarded by `SecurityAuthorizationAspect`, rejecting unauthorized requests with `403 Forbidden` or `401 Unauthorized`.

---

## 2. Role Taxonomy & Hierarchy

```mermaid
graph TD
    ROLE_ADMIN["ROLE_ADMIN (Superuser - 100% Access)"] --> ROLE_OPERATOR["ROLE_OPERATOR / ROLE_DISPATCHER"]
    ROLE_ADMIN --> ROLE_SUPPORT["ROLE_SUPPORT"]
    ROLE_ADMIN --> ROLE_ANALYST["ROLE_ANALYST"]
    ROLE_ADMIN --> ROLE_USER["ROLE_USER (Passenger)"]
    ROLE_OPERATOR --> ROLE_STATION_MASTER["ROLE_STATION_MASTER"]
    ROLE_USER --> ANONYMOUS["ANONYMOUS / GUEST (Public Search & Status)"]
```

| Role | Name | Scope & Authority |
| :--- | :--- | :--- |
| **`ROLE_ADMIN`** | Administrator | Full unrestricted system access across all microservices, catalog mutations, seed operations, user management, and configuration. |
| **`ROLE_OPERATOR`** | Train Operator | Simulation lifecycle management, train generation, timetable adjustments, conflict management, and live speed overrides. |
| **`ROLE_DISPATCHER`** | Railway Dispatcher | Manual train holds, train releases, platform reassignments, priority changes, and live delay injections. |
| **`ROLE_STATION_MASTER`** | Station Master | Station display board configurations, platform updates, and local station notices. |
| **`ROLE_SUPPORT`** | Customer Support | User booking lookups, manual refund processing, customer notification dispatch, and feedback review moderation. |
| **`ROLE_ANALYST`** | Business Analyst | High-level analytics dashboards, OTP reports, energy efficiency metrics, and scenario post-mortem comparisons. |
| **`ROLE_USER`** | Passenger / Customer | Train catalog search, booking ticket lifecycle, payment processing, personal profile, reviews, and AI concierge. |
| **`ROLE_SYSTEM`** | Automated System | Internal service-to-service calls, Kafka event background processors, and telemetry ingestion. |
| **`ANONYMOUS`** | Public Guest | Unauthenticated catalog search, station directory, public live tracking, and login/registration. |

---

## 3. Microservice Endpoint Access Matrix

### 3.1. API Gateway (`api-gateway`, Port: 4000)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/auth/login` | `POST` | `ANONYMOUS` | User login & JWT issuance |
| `/api/v1/auth/register` | `POST` | `ANONYMOUS` | New passenger registration |
| `/api/v1/auth/refresh` | `POST` | `ANONYMOUS` | Token rotation & refresh |
| `/api/v1/auth/verify-email` | `POST` | `ANONYMOUS` | Verify user email address |
| `/api/v1/auth/otp/**` | `POST` | `ANONYMOUS` | OTP request and verification |
| `/api/v1/auth/mfa/verify` | `POST` | `ANONYMOUS` | MFA 2FA code challenge verification |
| `/api/v1/auth/bootstrap-admin` | `POST` | `ANONYMOUS` (Guarded) | One-time root admin bootstrap (only when 0 admins exist) |

---

### 3.2. User & Role Service (`user-service`, Port: 4001)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/users/{id}` | `GET` | `OWNER`, `ROLE_ADMIN`, `ROLE_SUPPORT` | Get user profile details |
| `/api/v1/users/{id}` | `PUT` | `OWNER`, `ROLE_ADMIN` | Update profile information |
| `/api/v1/users/{id}` | `DELETE` | `OWNER`, `ROLE_ADMIN` | Delete account (Last admin protected) |
| `/api/v1/users/by-email` | `GET` | `OWNER`, `ROLE_ADMIN` | Lookup user profile by email |
| `/api/v1/users/{id}/passengers/**` | `ALL` | `OWNER`, `ROLE_ADMIN` | Saved passenger directory CRUD |
| `/api/v1/users/{id}/preferences` | `ALL` | `OWNER`, `ROLE_ADMIN` | Travel preferences management |
| `/api/v1/roles` | `GET` | `ROLE_ADMIN`, `ROLE_SUPPORT` | List system role catalog and hierarchies |
| `/api/v1/roles/{name}` | `GET` | `ROLE_ADMIN` | Get role metadata by name |
| `/api/v1/roles` | `POST` | `ROLE_ADMIN` | Create custom system role |
| `/api/v1/users/{userId}/roles` | `GET` | `OWNER`, `ROLE_ADMIN` | Get roles assigned to a user |
| `/api/v1/users/{userId}/roles` | `PUT` | `ROLE_ADMIN` | Replace/assign user role set (Last admin protected) |
| `/api/v1/users/{userId}/roles/{roleName}` | `POST` | `ROLE_ADMIN` | Grant role to user |
| `/api/v1/users/{userId}/roles/{roleName}` | `DELETE` | `ROLE_ADMIN` | Revoke role from user (Last admin protected) |

---

### 3.3. Train Catalog Service (`train-catalog-service`, Port: 4002)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/trains` | `GET` | `ANONYMOUS` | Public train search between stations |
| `/api/v1/trains/all` | `GET` | `ANONYMOUS` | List all catalog trains |
| `/api/v1/trains/{id}` | `GET` | `ANONYMOUS` | Get train information by ID |
| `/api/v1/trains/{id}/schedule` | `GET` | `ANONYMOUS` | Get train timetable & station stops |
| `/api/v1/stations` | `GET` | `ANONYMOUS` | Search / list stations |
| `/api/v1/stations/{code}` | `GET` | `ANONYMOUS` | Get station details by code |
| `/api/v1/catalog/summary` | `GET` | `ANONYMOUS` | Get station and train catalog counts |
| `/api/v1/trains` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Create or update train catalog entry |
| `/api/v1/trains/batch` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Batch create train catalog entries |
| `/api/v1/trains/{id}/schedules` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Save train station schedule stops |
| `/api/v1/trains/{id}/coaches` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Save train coach configuration |
| `/api/v1/trains/{id}/inventories/generate`| `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Generate rolling inventory |
| `/api/v1/stations` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Create or update station |
| `/api/v1/stations/batch` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Batch import stations |
| `/api/v1/catalog/seed/**` | `POST` | `ROLE_ADMIN` | Seed catalog stations and trains |

---

### 3.4. Booking Service (`booking-service`, Port: 4003)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/bookings` | `POST` | `ROLE_USER`, `ROLE_ADMIN` | Initiate new ticket booking |
| `/api/v1/bookings/pnr/{pnr}` | `GET` | `ANONYMOUS` / `ROLE_USER` | Check live PNR status |
| `/api/v1/bookings/user` | `GET` | `ROLE_USER`, `ROLE_ADMIN` | View authenticated user's bookings |
| `/api/v1/bookings/{id}` | `GET` | `OWNER`, `ROLE_ADMIN`, `ROLE_SUPPORT` | View booking by ID |
| `/api/v1/bookings/{pnr}/cancel` | `POST` | `OWNER`, `ROLE_ADMIN` | Cancel ticket and initiate refund |

---

### 3.5. Payment Service (`payment-service`, Port: 4004)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/payments/initiate` | `POST` | `ROLE_USER`, `ROLE_ADMIN` | Create payment order / gateway intent |
| `/api/v1/payments/verify` | `POST` | `ROLE_USER`, `ROLE_ADMIN` | Verify payment signature and complete |
| `/api/v1/payments/refund` | `POST` | `ROLE_ADMIN`, `ROLE_SUPPORT`, `ROLE_SYSTEM` | Process manual or automated refund |
| `/api/v1/payments/webhook` | `POST` | `ROLE_SYSTEM` / Internal Gateway | Gateway webhook callback |
| `/api/v1/payments/{id}` | `GET` | `OWNER`, `ROLE_ADMIN`, `ROLE_SUPPORT` | View payment transaction details |
| `/api/v1/payments/booking/{bookingId}` | `GET` | `OWNER`, `ROLE_ADMIN`, `ROLE_SUPPORT` | View all payments for a booking |

---

### 3.6. Notification Service (`notification-service`, Port: 4005)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/notifications/inbox` | `GET` | `ROLE_USER`, `ROLE_ADMIN` | Get authenticated user inbox |
| `/api/v1/notifications/unread-count` | `GET` | `ROLE_USER`, `ROLE_ADMIN` | Get count of unread notifications |
| `/api/v1/notifications/{id}/read`| `PUT` | `OWNER`, `ROLE_ADMIN`, `ROLE_SUPPORT` | Mark individual notification as read |
| `/api/v1/notifications/read-all` | `PUT` | `ROLE_USER`, `ROLE_ADMIN` | Mark all user notifications as read |
| `/api/v1/notifications/clear-read`| `DELETE` | `ROLE_USER`, `ROLE_ADMIN` | Clear / delete all read notifications |
| `/api/v1/notifications/clear-all` | `DELETE` | `ROLE_USER`, `ROLE_ADMIN` | Clear / delete all notifications |
| `/api/v1/notifications/{id}` | `DELETE` | `OWNER`, `ROLE_ADMIN` | Delete specific notification |
| `/api/v1/notifications/device-token`| `POST` | `ROLE_USER`, `ROLE_ADMIN` | Register mobile / web push token |
| `/api/v1/notifications/send` | `POST` | `ROLE_ADMIN`, `ROLE_SUPPORT`, `ROLE_SYSTEM` | Dispatch targeted SMS/Email |
| `/api/v1/notifications/broadcast`| `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_SYSTEM`| Broadcast system alert/announcement |

---

### 3.7. Feedback Service (`feedback-service`, Port: 4006)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/feedback` | `POST` | `ROLE_USER`, `ROLE_ADMIN` | Submit train rating and review |
| `/api/v1/feedback/user` | `GET` | `ROLE_USER`, `ROLE_ADMIN` | View reviews submitted by user |
| `/api/v1/feedback/train/{trainId}` | `GET` | `ANONYMOUS` | View public reviews for train |
| `/api/v1/feedback/train/{trainId}/ratings` | `GET` | `ANONYMOUS` | View aggregated rating score |
| `/api/v1/feedback/{id}/moderate` | `PUT` | `ROLE_ADMIN`, `ROLE_SUPPORT` | Moderate / approve / reject review |

---

### 3.8. Insight Service (`insight-service`, Port: 4007)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/ai/chat` | `POST` | `ROLE_USER`, `ROLE_ADMIN` | Conversational AI Passenger Concierge |
| `/api/v1/ai/recommendations` | `GET` | `ROLE_USER`, `ROLE_ADMIN` | Personalized travel recommendations |
| `/api/v1/ai/predict/price` | `POST` | `ANONYMOUS` | Dynamic fare estimation |
| `/api/v1/ai/predict/delay` | `GET` | `ANONYMOUS` | ML delay probability prediction |
| `/api/v1/ai/analytics/dashboard`| `GET` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_ANALYST`| High-level operations analytics |

---

### 3.9. Simulation Service (`simulation-service`, Port: 4008)
| Endpoint | Method | Required Roles | Description |
| :--- | :---: | :--- | :--- |
| `/api/v1/simulations` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Create new simulation run |
| `/api/v1/simulations` | `GET` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | List simulation runs |
| `/api/v1/simulations/{id}/start` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Start simulation engine |
| `/api/v1/simulations/{id}/pause` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Pause virtual clock |
| `/api/v1/simulations/{id}/resume`| `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Resume virtual clock |
| `/api/v1/simulations/{id}/stop` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Terminate simulation |
| `/api/v1/simulations/{id}/speed` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Change time multiplier (1x-60x) |
| `/api/v1/simulations/{id}/generate`| `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Rolling horizon train generator |
| `/api/v1/simulations/{id}/dispatch/**` | `POST` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER` | Manual holds, platform assigns, priority changes, delay injections |
| `/api/v1/simulations/{id}/ai/**` | `ALL` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER`, `ROLE_ANALYST` | AI Dispatch Copilot, RAG incident indexing & Autopilot routing |
| `/api/v1/simulations/{id}/analytics/**`| `ALL` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_ANALYST` | OTP, physics energy metrics & post-mortem reports |
| `/api/v1/simulations/{id}/stations/{code}/display-board` | `GET` | `ANONYMOUS` | Live Station Arrivals/Departures Board |
| `/api/v1/simulations/{id}/trains/live` | `GET` | `ANONYMOUS` | Live GPS train locations |
| `/api/v1/simulations/{id}/trains/{opId}/eta` | `GET` | `ANONYMOUS` | Live ETA and current transit state |
| `/api/v1/simulations/{id}/trains/{opId}/inventory` | `GET` | `ANONYMOUS` | Dynamic seat inventory & occupancy |
| `/api/v1/simulations/{id}/coaches/{coachId}/seats` | `GET` | `ANONYMOUS` | Real-time coach seat layout & status |
| `/api/v1/simulations/{id}/alerts` | `GET` | `ANONYMOUS` | Real-time passenger disruption feed |

---

## 4. Developer Usage Guide

### Using Declarative Annotations

#### Restricting to Specific Roles:
```java
@PostMapping("/hold")
@RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
public ResponseEntity<Void> holdTrain(...) {
    // Execution will only reach here if UserContext has one of these roles (or ROLE_ADMIN)
}
```

#### Restricting Exclusively to Admin:
```java
@PostMapping("/seed/stations")
@RequireAdmin
public ResponseEntity<ApiResponse<Map<String, Object>>> seedStations(...) {
    // Only ROLE_ADMIN or ROLE_SYSTEM can invoke this
}
```

#### Programmatic Checking:
```java
// Inside any service or business logic:
if (UserContext.isAdmin()) {
    // Perform admin bypass
}

UserContext.requireOwnerOrAdmin(targetUserId);
```
