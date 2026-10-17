# RailConnect — Enterprise Microservices Architecture Specification

## 1. Executive Summary

RailConnect is a distributed, event-driven railway reservation, operational dispatching, and transit intelligence platform. Designed to withstand extreme concurrent transaction surges (such as Tatkal booking windows) while maintaining deterministic safety and real-time operational fidelity, the architecture is partitioned into **9 independently deployable Spring Boot microservices**.

---

## 2. Global Microservices Catalogue

```mermaid
graph TD
    Client[Web & Mobile Clients] --> Gateway[API Gateway : 4000]
    
    subgraph Identity & Catalog
        Gateway --> UserSvc[user-service : 4001]
        Gateway --> CatalogSvc[train-catalog-service : 4002]
    end

    subgraph Core Commerce & Booking
        Gateway --> BookingSvc[booking-service : 4003]
        Gateway --> PaymentSvc[payment-service : 4004]
    end

    subgraph Customer Engagement & Intelligence
        Gateway --> NotifSvc[notification-service : 4005]
        Gateway --> FeedbackSvc[feedback-service : 4006]
        Gateway --> InsightSvc[insight-service : 4007]
    end

    subgraph Operations & Simulation
        Gateway --> SimSvc[simulation-service : 4008]
    end

    BookingSvc -.->|Kafka: booking.events| CatalogSvc
    BookingSvc -.->|Kafka: booking.events| NotifSvc
    PaymentSvc -.->|Kafka: payment.events| BookingSvc
    PaymentSvc -.->|Kafka: payment.events| NotifSvc
    SimSvc -.->|Kafka: simulation.*| NotifSvc
    FeedbackSvc -.->|Kafka: feedback.events| InsightSvc
```

### Microservice Matrix

| Service | Port | Primary Database | Key Capabilities |
| :--- | :---: | :--- | :--- |
| **`api-gateway`** | `4000` | — | Reverse proxy routing, JWT token extraction, Rate limiting (Token Bucket via Redis), Correlation ID tracking |
| **`user-service`** | `4001` | `railconnect_users` | Centralized identity, HS512 JWT, AES-GCM TOTP MFA, dynamic RBAC, master passenger list |
| **`train-catalog-service`** | `4002` | `railconnect_train_catalogs` | Static stations, trains, routes, coach layouts, seat pricing, inventory caching |
| **`booking-service`** | `4003` | `railconnect_bookings` | 10-digit PNR lifecycle, Tatkal booking rules, RAC/Waitlist promotion engine, booking saga |
| **`payment-service`** | `4004` | `railconnect_payments` | Cashfree & Razorpay gateway adapters, idempotency locks, refund processing |
| **`notification-service`** | `4005` | `railconnect_notifications` | Email, SMS, Web Push, Kafka event consumer, user in-app notification inbox |
| **`feedback-service`** | `4006` | `railconnect_feedbacks` | Ratings, reviews, sentiment scoring, moderation workflows |
| **`insight-service`** | `4007` | `railconnect_insights` | Spring AI conversational concierge, dynamic pricing models, delay forecasting |
| **`simulation-service`** | `4008` | `railconnect_simulations` | Real-time train simulation, rolling horizon generation, physics position engine, AI dispatch advisor |

---

## 3. Asynchronous Event-Driven Architecture (Kafka)

RailConnect uses Apache Kafka as its high-throughput event backbone. Events are serialized as JSON with correlation metadata.

### Core Topics & Event Types
- **`auth.events`**: `USER_REGISTERED`, `USER_LOGGED_IN`, `MFA_ENABLED`, `ADMIN_BOOTSTRAPPED`, `USER_ROLES_UPDATED`
- **`booking.events`**: `BOOKING_INITIATED`, `BOOKING_CONFIRMED`, `BOOKING_CANCELLED`, `RAC_PROMOTED`, `TICKET_REFUNDED`
- **`payment.events`**: `PAYMENT_PENDING`, `PAYMENT_SUCCESS`, `PAYMENT_FAILED`, `REFUND_PROCESSED`
- **`notification.events`**: SMS/Email/Push dispatch triggers
- **`simulation.train.state`**: High-frequency train state transitions (`SCHEDULED`, `RUNNING`, `HELD`, `ARRIVED`)
- **`simulation.delay.event`**: Cascaded delay propagation events
- **`simulation.dispatch.decision`**: Audit log of automated and manual dispatch commands
- **`simulation.clock.tick`**: Virtual simulation time synchronization

---

## 4. Shared Standards & Common Module (`railconnect-common`)

All services depend on `com.railconnect:railconnect-common` (Java 25) which provides:
1. **Unified Response Envelope:** `ApiResponse<T>` with status, data, error details, timestamp, and correlation ID.
2. **Global Exception Handling:** `@RestControllerAdvice` mapping domain exceptions (`ResourceNotFoundException`, `ValidationException`, `DuplicateResourceException`, `UnauthorizedException`) to standard HTTP error envelopes.
3. **Correlation ID Filter:** Injects `X-Correlation-Id` into `MDC` and response headers for end-to-end distributed tracing.
4. **Security Annotations:** `@RequireAdmin`, `@RequireRoles(...)` declarative security interceptors.
