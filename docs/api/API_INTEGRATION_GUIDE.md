# RailConnect — Full-Stack API & WebSocket Integration Guide

> **Document Version:** `2.1.0-PROD`  
> **Target Audience:** Frontend Web & Mobile Engineering Teams (React, Next.js, React Native, Vue, Flutter), Operations & DevOps Engineers  
> **API Gateway Base URL:** `http://localhost:4000` (Production: `https://api.railconnect.io`)  
> **Notification WebSocket URL:** `ws://localhost:4000/ws-notify`  
> **Simulation WebSocket URL:** `ws://localhost:4008/ws/simulation`

---

## Table of Contents
1. [Architecture & Gateway Routing](#1-architecture--gateway-routing)
2. [Global Communication Protocols & Standards](#2-global-communication-protocols--standards)
3. [Authentication & RBAC Lifecycle](#3-authentication--rbac-lifecycle)
4. [Complete REST API Specification across 9 Microservices](#4-complete-rest-api-specification-across-9-microservices)
   - [1. Authentication & Session Security Service (`/api/v1/auth`)](#1-authentication--session-security-service)
   - [2. User Profile & Role Administration (`/api/v1/users`, `/api/v1/roles`)](#2-user-profile--role-administration)
   - [3. Train Catalog, Stations & Inventory Service (`/api/v1/trains`, `/api/v1/stations`)](#3-train-catalog-stations--inventory-service)
   - [4. Booking & PNR Reservation Service (`/api/v1/bookings`)](#4-booking--pnr-reservation-service)
   - [5. Payment, Refund & Webhook Gateway (`/api/v1/payments`)](#5-payment-refund--webhook-gateway)
   - [6. Notification & Inbox Service (`/api/v1/notifications`)](#6-notification--inbox-service)
   - [7. Feedback & Reviews Service (`/api/v1/feedback`)](#7-feedback--reviews-service)
   - [8. AI Passenger Concierge & Predictive Insights (`/api/v1/ai`)](#8-ai-passenger-concierge--predictive-insights)
   - [9. Real-Time Operations & Simulation Service (`/api/v1/simulations`)](#9-real-time-operations--simulation-service)
5. [Real-Time WebSocket Integration](#5-real-time-websocket-integration)

---

## 1. Architecture & Gateway Routing

All UI communication routes through the **API Gateway** on port `4000`:

```mermaid
graph TD
    UI[Frontend Client / Operations Dashboard] -->|HTTP REST| GW[API Gateway: 4000]
    UI -->|WebSocket STOMP| GW
    
    GW -->|/api/v1/auth/**, /api/v1/users/**, /api/v1/roles/**| US[User Service :4001]
    GW -->|/api/v1/trains/**, /stations/**, /availability/**, /inventory/**| TC[Train Catalog Service :4002]
    GW -->|/api/v1/bookings/**| BS[Booking Service :4003]
    GW -->|/api/v1/payments/**| PS[Payment Service :4004]
    GW -->|/api/v1/notifications/**, /ws-notify/**| NS[Notification Service :4005]
    GW -->|/api/v1/feedback/**| FS[Feedback Service :4006]
    GW -->|/api/v1/ai/**| IS[Insight Service :4007]
    GW -->|/api/v1/simulations/**| SS[Simulation Service :4008]
```

### Gateway Routing Table

| Route Path Prefix | Target Microservice | Security | Notes |
| :--- | :--- | :---: | :--- |
| `/api/v1/auth/**` | `user-service:4001` | Public / Token | Registration, login, MFA, OTP, password recovery, admin bootstrap |
| `/api/v1/users/**` | `user-service:4001` | JWT Auth | Profiles, addresses, passenger master list, user roles |
| `/api/v1/roles/**` | `user-service:4001` | `ROLE_ADMIN` | Role catalog, dynamic custom role creation |
| `/api/v1/stations/**` | `train-catalog-service:4002` | Public | Station search, junction graph data |
| `/api/v1/trains/**` | `train-catalog-service:4002` | Public | Train search, schedule timetable, coach composition |
| `/api/v1/availability/**` | `train-catalog-service:4002` | Public | Real-time seat availability checks |
| `/api/v1/bookings/**` | `booking-service:4003` | JWT Auth | PNR booking, seat holds, cancellations, waitlist status |
| `/api/v1/payments/**` | `payment-service:4004` | JWT Auth | Razorpay/Cashfree checkout, payment verification, refunds |
| `/api/v1/notifications/**` | `notification-service:4005` | JWT Auth | User notification inbox, unread counts, preferences |
| `/api/v1/feedback/**` | `feedback-service:4006` | Public / JWT | Train reviews, ratings, sentiment moderation |
| `/api/v1/ai/**` | `insight-service:4007` | JWT Auth | Spring AI concierge, dynamic pricing estimation |
| `/api/v1/simulations/**` | `simulation-service:4008` | `ROLE_ADMIN` / `ROLE_DISPATCHER` | Scenario execution, dispatching, AI Copilot, live tracking |

---

## 2. Global Communication Protocols & Standards

### Unified Response Envelope (`ApiResponse<T>`)
Every JSON response follows the standardized envelope:
```json
{
  "success": true,
  "data": { ... },
  "message": "Operation completed successfully",
  "timestamp": "2026-08-23T14:30:00Z",
  "correlationId": "c62f275e-99f2-4bd5-aefc-a690e0b355cf"
}
```

### Standard Error Envelope (`ApiError`)
```json
{
  "success": false,
  "status": 400,
  "error": "BAD_REQUEST",
  "message": "Cannot remove the administrator role from the last remaining active administrator account.",
  "timestamp": "2026-08-23T14:30:00Z",
  "correlationId": "c62f275e-99f2-4bd5-aefc-a690e0b355cf"
}
```

---

## 3. Authentication & RBAC Lifecycle

1. **Obtaining Access Token:** Call `POST /api/v1/auth/login`. If MFA is active, provide TOTP code to `POST /api/v1/auth/mfa/verify`.
2. **Injecting Token:** Send `Authorization: Bearer <JWT_TOKEN>` on all protected endpoints.
3. **Session Refresh:** When access token expires (HTTP 401), exchange `refreshToken` at `POST /api/v1/auth/refresh-token`.
4. **Bootstrap First Admin:** When 0 admins exist, call `POST /api/v1/auth/bootstrap-admin` with `BOOTSTRAP_MASTER_KEY`.

---

## 4. Complete REST API Specification across 9 Microservices

### 1. Authentication & Session Security Service
- `POST /api/v1/auth/register` — Register passenger
- `POST /api/v1/auth/login` — Authenticate
- `POST /api/v1/auth/mfa/verify` — Verify TOTP / backup code
- `POST /api/v1/auth/refresh-token` — Rotate tokens
- `POST /api/v1/auth/logout` — Logout single session
- `POST /api/v1/auth/logout-all` — Logout all active devices
- `POST /api/v1/auth/bootstrap-admin` — Bootstrap root admin

### 2. User Profile & Role Administration
- `GET /api/v1/users/me` — Current user profile
- `PUT /api/v1/users/me` — Update profile
- `GET /api/v1/roles` — List system roles (`@RequireAdmin`)
- `POST /api/v1/roles` — Create custom role (`@RequireAdmin`)
- `GET /api/v1/users/{userId}/roles` — View user roles
- `PUT /api/v1/users/{userId}/roles` — Assign roles to user (`@RequireAdmin`)
- `POST /api/v1/users/{userId}/roles/{roleName}` — Grant single role (`@RequireAdmin`)
- `DELETE /api/v1/users/{userId}/roles/{roleName}` — Revoke single role (`@RequireAdmin`)

### 3. Train Catalog, Stations & Inventory Service
- `GET /api/v1/stations` — Search station catalog
- `GET /api/v1/trains/search` — Search trains between origin & destination
- `GET /api/v1/trains/{id}/schedule` — View timetable stops
- `GET /api/v1/availability` — Check real-time seat availability

### 4. Booking & PNR Reservation Service
- `POST /api/v1/bookings` — Create seat reservation hold
- `GET /api/v1/bookings/pnr/{pnr}` — Track PNR status
- `POST /api/v1/bookings/{id}/cancel` — Cancel ticket with automated refund calculation

### 5. Payment, Refund & Webhook Gateway
- `POST /api/v1/payments` — Initiate payment session (Razorpay / Cashfree)
- `POST /api/v1/payments/verify` — Verify cryptographic payment signature
- `POST /api/v1/webhooks/razorpay` — Razorpay webhook listener
- `POST /api/v1/webhooks/cashfree` — Cashfree webhook listener

### 6. Notification & Inbox Service
- `GET /api/v1/notifications` — Retrieve user notification inbox
- `PATCH /api/v1/notifications/{id}/read` — Mark alert as read

### 7. Feedback & Reviews Service
- `POST /api/v1/feedback` — Submit train review with 5-point rating
- `GET /api/v1/feedback/train/{trainNumber}` — View aggregated train ratings & sentiment

### 8. AI Passenger Concierge & Predictive Insights
- `GET /api/v1/ai/providers/status` — Live health check of OpenAI & Gemini LLM providers & feature flags
- `POST /api/v1/ai/chat` — Conversational booking concierge with multi-turn history & real-time tool calling
- `GET /api/v1/ai/conversations` — Retrieve past conversational concierge sessions
- `GET /api/v1/ai/conversations/{id}/messages` — Retrieve message history with tool execution metadata
- `GET /api/v1/ai/recommendations` — Fetch personalized AI travel recommendations
- `POST /api/v1/ai/recommendations/generate` — Generate on-demand AI travel recommendations with corridor preferences
- `POST /api/v1/ai/predict/price` — Dynamic pricing estimation with AI demand reasoning & surge alerts
- `GET /api/v1/ai/predict/delay` — Transit delay risk forecasting & punctuality probability
- `GET /api/v1/ai/analytics/dashboard` — Macro railway network analytics & operational KPIs
- `GET /api/v1/ai/analytics/insights` — Executive AI operational summary & actionable recommendations

#### Station Intelligence (`/api/v1/ai/stations`)

Public reads; writes require `ROLE_ADMIN` or `ROLE_OPERATOR`.

- `GET /api/v1/ai/stations/{code}/intelligence` — Canonical identity, facilities with trust state, alerts
- `GET /api/v1/ai/stations/{code}/facilities` — Facilities only, one entry per category
- `GET /api/v1/ai/stations/{code}/alerts` — Live alerts, with `alertsAvailable`
- `POST /api/v1/ai/stations/{code}/facilities` — Record a facility fact (requires a `source`)
- `POST /api/v1/ai/stations/aliases` — Register an alias resolving to a canonical code

`facilities` returns **every** category, with `status` of `AVAILABLE`, `UNAVAILABLE`, `UNKNOWN` or
`STALE`. `UNKNOWN` means no registry entry exists; it is never rendered as "the station has no lift".

> Note the `/ai/` prefix: `/api/v1/stations/**` routes to train-catalog-service, so station
> intelligence lives under the insight-service prefix to avoid being shadowed.

#### Journeys, Timeline & Alternatives (`/api/v1/ai/journeys`)

All endpoints require authentication and are owner-scoped from `X-User-Id`; no user id is accepted
as a parameter.

- `GET /api/v1/ai/journeys` — The caller's journeys, or a structured ambiguity listing
- `GET /api/v1/ai/journeys/{journeyId}/context` — Assembled journey facts, each with `source` and `sourceAsOf`
- `GET /api/v1/ai/journeys/{journeyId}/timeline` — Ordered milestones; `?sinceVersion=` for incremental polling
- `POST /api/v1/ai/journeys/{journeyId}/timeline/rebuild` — Reset the projection so it repopulates from source
- `GET /api/v1/ai/journeys/alternatives` — Ranked alternatives (`origin`, `destination`, `travelDate`, optional `travelClass`, `excludeTrain`, `originalArrival`)
- `GET /api/v1/ai/journeys/rebooking-handoff` — Deep link into the booking flow (`trainNumber`, `travelDate`, optional `travelClass`, `origin`, `destination`)

A journey not owned by the caller returns **404, not 403** — "forbidden" would confirm the booking
exists. `journeyId` is absent from the context payload by design; PNR and fare are never included.

`alternatives` returns `503` when the catalog is unreachable, which is distinct from `available: true`
with an empty list ("there are none"). Every option carries `sourceAsOf` and `expiresAt`; `fare` is
`null` because the catalog's availability payload does not include one.

`rebooking-handoff` returns mode `OFFICIAL_HANDOFF`. The platform does **not** modify an existing
booking: booking-service exposes no exchange operation, so the link opens the standard flow with the
verified train, date and class pre-filled.

#### Notification & Accessibility Preferences

Owner-scoped; there is deliberately **no user id in the path**.

- `GET /api/v1/me/notification-preferences` — The caller's preferences
- `PUT /api/v1/me/notification-preferences` — Replace them (topics, channels, quiet hours with IANA zone)
- `GET /api/v1/me/accessibility` — The caller's accessibility profile
- `PUT /api/v1/me/accessibility` — Create or replace it
- `DELETE /api/v1/me/accessibility` — Delete it (a real delete, not a soft flag)
- `GET /api/v1/me/accessibility/evaluate?station=` — Evaluate stated needs against stations

Accessibility needs are nullable: `null` means "not stated", which is deliberately different from
`false`. Evaluation returns `PASS`, `FAIL` or `UNKNOWN`; **`UNKNOWN` is treated as a failure**, so an
unverified route is withheld rather than recommended.

### 9. Real-Time Operations & Simulation Service
- `POST /api/v1/simulations` — Create simulation scenario
- `POST /api/v1/simulations/{id}/generate` — Generate rolling timetable & seat inventory
- `POST /api/v1/simulations/{id}/start` — Start physics loop and clock
- `POST /api/v1/simulations/{id}/speed` — Change clock speed (1.0x – 60.0x)
- `POST /api/v1/simulations/{id}/pause` — Pause simulation
- `POST /api/v1/simulations/{id}/resume` — Resume simulation
- `POST /api/v1/simulations/{id}/dispatch/hold` — Hold train at signal
- `POST /api/v1/simulations/{id}/dispatch/release` — Release train
- `POST /api/v1/simulations/{id}/dispatch/platform` — Reassign platform
- `POST /api/v1/simulations/{id}/dispatch/inject-delay` — Inject section delay
- `POST /api/v1/simulations/{id}/ai/evaluate` — AI Copilot resolution recommendation
- `GET /api/v1/simulations/{id}/ai/rag/precedents` — RAG historical incident precedents
- `GET /api/v1/simulations/{id}/passenger/stations/{code}/board` — Station arrivals/departures board
- `GET /api/v1/simulations/{id}/analytics/otp` — On-Time Performance report
- `GET /api/v1/simulations/{id}/analytics/energy` — Traction energy & regenerative recovery metrics
