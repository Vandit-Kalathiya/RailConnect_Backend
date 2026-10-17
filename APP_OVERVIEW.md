# RailConnect — System & Platform Architecture Overview

> **RailConnect** is an enterprise-grade distributed railway reservation, operational dispatching, and real-time transit simulation platform built on **Java 25**, **Spring Boot 4.1.0**, **Apache Kafka**, **PostgreSQL**, **Redis**, **InfluxDB**, **Qdrant Vector DB**, and **Spring AI**.

---

## 1. High-Level System Architecture

RailConnect consists of **9 independently deployable microservices** orchestrated via an API Gateway and asynchronous event streams.

```mermaid
graph TD
    Client[Web & Mobile Clients] --> Gateway[API Gateway : 4000]
    
    subgraph Identity & Static Data
        Gateway --> UserSvc[User & Auth Service : 4001]
        Gateway --> CatalogSvc[Train Catalog Service : 4002]
    end

    subgraph Commerce & Bookings
        Gateway --> BookingSvc[Booking Service : 4003]
        Gateway --> PaymentSvc[Payment Service : 4004]
    end

    subgraph Customer Engagement & Intelligence
        Gateway --> NotifSvc[Notification Service : 4005]
        Gateway --> FeedbackSvc[Feedback Service : 4006]
        Gateway --> InsightSvc[Insight AI Service : 4007]
    end

    subgraph Operational Simulation
        Gateway --> SimSvc[Simulation Service : 4008]
    end

    BookingSvc -.->|Kafka: booking.events| CatalogSvc
    BookingSvc -.->|Kafka: booking.events| NotifSvc
    PaymentSvc -.->|Kafka: payment.events| BookingSvc
    PaymentSvc -.->|Kafka: payment.events| NotifSvc
    FeedbackSvc -.->|Kafka: feedback.events| InsightSvc
    SimSvc -.->|Kafka: simulation.*| NotifSvc
```

---

## 2. Microservice Catalogue & Responsibilities

| Service | Port | Database Schema | Primary Responsibilities |
| :--- | :---: | :--- | :--- |
| **`api-gateway`** | `4000` | — | Centralized reverse proxy, JWT authentication filter, Redis rate limiting, correlation ID injection |
| **`user-service`** | `4001` | `railconnect_users` | Identity management, HS512 JWT, AES-GCM TOTP MFA, dynamic RBAC, zero-to-one admin bootstrap, passenger master list |
| **`train-catalog-service`** | `4002` | `railconnect_train_catalogs` | Static stations, train routes, timetables, coach compositions, dynamic seat pricing, inventory caching |
| **`booking-service`** | `4003` | `railconnect_bookings` | 10-digit PNR generation, Tatkal booking rules, race-condition-free seat reservations, RAC/Waitlist queue promotion |
| **`payment-service`** | `4004` | `railconnect_payments` | Cashfree & Razorpay gateway integrations, payment signature verification, idempotency locks, automated refunds |
| **`notification-service`** | `4005` | `railconnect_notifications` | Multi-channel delivery (Email, SMS, Web Push), user notification inbox, Kafka event consumer |
| **`feedback-service`** | `4006` | `railconnect_feedbacks` | Train ratings across 5 dimensions, passenger reviews, sentiment analysis, moderation workflows |
| **`insight-service`** | `4007` | `railconnect_insights` | Spring AI conversational concierge, real-time dynamic pricing estimation, corridor delay forecasting |
| **`simulation-service`** | `4008` | `railconnect_simulations` | Real-time transit simulation, rolling generation, physics-based GPS position engine, AI dispatch advisor, STOMP WebSockets |

---

## 3. Key Platform Capabilities

### 3.1 Commercial Passenger Experience
- **High-Concurrency Ticket Booking**: Pessimistic seat locking with 5-minute TTL holds and automated RAC/Waitlist promotion upon ticket cancellations.
- **Multi-Factor Authentication (MFA)**: TOTP authenticator app support with encrypted secrets and 8 single-use backup recovery codes.
- **Multi-Channel Notifications**: Real-time push notifications, transactional emails, and SMS alerts.
- **AI Passenger Concierge**: Tool-calling conversational assistant powered by Spring AI.

### 3.2 Real-Time Railway Operations & Simulation
- **Digital Twin Simulation Engine**: 17-state train lifecycle machine, virtual clock acceleration (1.0x to 60.0x), and live physics-based GPS tracking.
- **Deterministic AI Safety**: AI dispatch recommendations are validated deterministically to prevent priority inversions and headway violations.
- **Semantic Vector Memory (RAG)**: Historical railway incident precedent retrieval powered by Qdrant Vector DB.
- **Passenger Display Boards**: Live arrival/departure boards for any station with real-time delay estimations and dynamic platform allocations.

---

## 4. Documentation Index

Detailed specifications are organized in the [`docs/`](./docs) directory:

```
docs/
├── simulation/
│   ├── SIMULATION_USER_GUIDE.md        # Step-by-step operations & execution guide
│   ├── SIMULATION_ARCHITECTURE.md      # Physics position engine & state machines
│   └── AI_COPILOT_AND_RAG.md           # Vector DB memory, RAG, deterministic safety
├── security/
│   ├── RBAC_SPECIFICATION.md           # Roles, hierarchy, bootstrap API, last admin protection
│   └── AUTHENTICATION_AND_MFA.md       # HS512 JWT, token rotation, TOTP & AES-GCM
├── api/
│   └── API_INTEGRATION_GUIDE.md        # Comprehensive REST contracts across all 9 services
├── architecture/
│   ├── SYSTEM_ARCHITECTURE.md          # Global microservices design & Kafka topics
│   └── SIMULATION_ARCHITECTURE.md      # Simulation engine deep dive
└── operations/
    ├── DATA_INITIALIZATION_RUNBOOK.md  # Database seeding & Flyway migrations
    └── OBSERVABILITY_AND_MONITORING.md # Prometheus, Grafana, InfluxDB, Kafka UI
```
