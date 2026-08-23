# RailConnect — Role-Based Access Control (RBAC) & Identity Security Specification

## 1. Overview & Security Invariants

RailConnect enforces a centralized, strictly validated Role-Based Access Control (RBAC) and identity model across all 9 microservices. Authentication and authorization are coordinated between `api-gateway` (Port 4000) and `user-service` (Port 4001).

---

## 2. System Role Hierarchy & Permissions

| Role | Hierarchy Level | Target Audience | Key Capabilities & Authorization Scope |
| :--- | :---: | :--- | :--- |
| **`ROLE_ADMIN`** | **4** | System Superadmins | Full system access, dynamic role provisioning, user role assignment/revocation, cluster management |
| **`ROLE_DISPATCHER`** | **3** | Operations & Dispatchers | Track occupancy management, signal holds, platform assignments, delay injection, AI Copilot evaluation |
| **`ROLE_OPERATOR`** | **2** | Station & Line Operators | Station display board management, simulation scenario execution, train status inspection |
| **`ROLE_ANALYST`** | **1** | BI & Data Analysts | Analytics dashboards, On-Time Performance (OTP) reports, energy consumption auditing, post-mortems |
| **`ROLE_USER`** | **0** | Passengers & Customers | Ticket reservation, PNR lifecycle, profile preferences, reviews, payments |

---

## 3. Core Security Invariants

### 3.1 Zero-to-One Bootstrap Mechanism
- When a fresh RailConnect system starts with **zero active administrators** (`countActiveAdmins() == 0`):
  1. **Automatic Startup Provisioning**: `AdminBootstrapRunner` reads `INITIAL_ADMIN_EMAIL`, `INITIAL_ADMIN_PASSWORD`, and `INITIAL_ADMIN_NAME` from `.env` and seeds or elevates the initial Superadmin.
  2. **Guarded Bootstrap Endpoint**: `POST /api/v1/auth/bootstrap-admin` accepts `BootstrapAdminRequest` authenticated by `BOOTSTRAP_MASTER_KEY`.
- **Once 1 or more active administrators exist in the database, the bootstrap endpoint is permanently locked** and will reject further bootstrap requests with `400 ValidationException`.

### 3.2 Last Administrator Protection
- The system strictly forbids deleting or demoting an administrator account if `countActiveAdmins() <= 1`.
- Any attempt to remove `ROLE_ADMIN` from the last remaining admin will throw `400 ValidationException` ("Cannot remove the administrator role from the last remaining active administrator account").

### 3.3 Dynamic Role Modification & Session Invalidation
- When a user's roles are modified via `PUT /api/v1/users/{userId}/roles`:
  1. All active refresh tokens for the user are immediately revoked in `railconnect_users`.
  2. The timestamp is updated in Redis under `user:roles_updated:{userId}`.
  3. A security audit event `AuthEventType.USER_ROLES_UPDATED` is published to Kafka topic `auth.events`.

---

## 4. Role Management Endpoints

All role administration endpoints require `ROLE_ADMIN` privileges.

### 4.1 List All System Roles
- **Method:** `GET /api/v1/roles`
- **Security:** `@RequireAdmin`
- **Response:**
  ```json
  {
    "success": true,
    "data": [
      {
        "id": "role-admin",
        "name": "ROLE_ADMIN",
        "description": "Superuser administrator with full platform control",
        "hierarchyLevel": 4,
        "systemRole": true,
        "createdAt": "2026-08-23T00:00:00Z"
      },
      {
        "id": "role-dispatcher",
        "name": "ROLE_DISPATCHER",
        "description": "Operational train dispatcher with signal and routing authority",
        "hierarchyLevel": 3,
        "systemRole": true,
        "createdAt": "2026-08-23T00:00:00Z"
      }
    ],
    "message": "Roles retrieved successfully"
  }
  ```

### 4.2 Create a Custom Role
- **Method:** `POST /api/v1/roles`
- **Security:** `@RequireAdmin`
- **Request Body:**
  ```json
  {
    "name": "ROLE_STATION_SUPERVISOR",
    "description": "Station level operational supervisor",
    "hierarchyLevel": 2
  }
  ```

### 4.3 Assign Roles to a User (Replace Set)
- **Method:** `PUT /api/v1/users/{userId}/roles`
- **Security:** `@RequireAdmin`
- **Request Body:**
  ```json
  {
    "roles": ["ROLE_USER", "ROLE_DISPATCHER"],
    "reason": "Promoted to Western Corridor dispatch officer"
  }
  ```

### 4.4 Grant a Specific Role to User
- **Method:** `POST /api/v1/users/{userId}/roles/{roleName}`
- **Security:** `@RequireAdmin`

### 4.5 Revoke a Specific Role from User
- **Method:** `DELETE /api/v1/users/{userId}/roles/{roleName}`
- **Security:** `@RequireAdmin`

### 4.6 Get User Assigned Roles
- **Method:** `GET /api/v1/users/{userId}/roles`
- **Security:** Authenticated Owner or `@RequireAdmin`

---

## 5. First Administrator Bootstrap API

- **Method:** `POST /api/v1/auth/bootstrap-admin`
- **Security:** Unauthenticated (Guarded by `BOOTSTRAP_MASTER_KEY` and `countActiveAdmins() == 0`)
- **Request Body:**
  ```json
  {
    "email": "superadmin@railconnect.com",
    "bootstrapMasterKey": "your-secure-bootstrap-master-key-from-env"
  }
  ```
- **Response (HTTP 200 OK):**
  ```json
  {
    "success": true,
    "data": {
      "accessToken": "eyJhbGciOiJIUzUxMiJ9...",
      "refreshToken": "7f8b9c...",
      "expiresIn": 3600,
      "userId": "user-uuid",
      "email": "superadmin@railconnect.com",
      "roles": ["ROLE_USER", "ROLE_ADMIN"]
    },
    "message": "Root administrator bootstrapped successfully"
  }
  ```
