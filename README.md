# RailConnect

[![Java 25](https://img.shields.io/badge/Java-25-orange.svg)](https://jdk.java.net/25/)
[![Spring Boot 4.1.0](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Microservices 9](https://img.shields.io/badge/Microservices-9%20Services-blue.svg)](#2-microservices-catalogue)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> **RailConnect** is an enterprise-grade distributed railway reservation, operations dispatching, and real-time transit intelligence platform built with Spring Boot microservices, Apache Kafka, PostgreSQL, Redis, InfluxDB, Qdrant Vector DB, and Spring AI.

---

## 1. Overview & Platform Highlights

- **Event-Driven Saga Orchestration**: Asynchronous booking, payment verification, and seat inventory lifecycle coordinated across Apache Kafka.
- **Race-Condition-Free Inventory**: Pessimistic/optimistic seat locking with 5-minute TTL holds and automated RAC/Waitlist promotion upon cancellation.
- **High-Fidelity Transit Simulation**: Digital twin simulation with 17-state train lifecycle machine, virtual clock acceleration (1.0x to 60.0x), and physics-based GPS position interpolation.
- **Deterministic AI Safety & Copilot**: Spring AI advisor with Qdrant vector semantic memory (RAG) enforcing *"AI Never Bypasses Determinism"*.
- **Multi-Factor Security & Dynamic RBAC**: Centralized HS512 JWT authentication, AES-GCM encrypted TOTP MFA, dynamic custom role management, and last-admin protection.
- **Zero-Touch Observability**: Prometheus metrics, Grafana dashboards, InfluxDB telemetry, and Kafbat Kafka UI.

📖 **Detailed Architectural Overview:** See [**`APP_OVERVIEW.md`**](./APP_OVERVIEW.md).

---

## 2. Microservices Catalogue

```mermaid
graph TD
    Client[Web / Mobile Clients] --> Gateway[API Gateway : 4000]
    Gateway --> UserSvc[User & Auth Service : 4001]
    Gateway --> CatalogSvc[Train Catalog Service : 4002]
    Gateway --> BookingSvc[Booking Service : 4003]
    Gateway --> PaymentSvc[Payment Service : 4004]
    Gateway --> NotifSvc[Notification Service : 4005]
    Gateway --> FeedbackSvc[Feedback Service : 4006]
    Gateway --> InsightSvc[Insight AI Service : 4007]
    Gateway --> SimSvc[Simulation Service : 4008]
```

| Service | Port | Database / Schema | Primary Responsibility |
| :--- | :---: | :--- | :--- |
| **[`api-gateway`](./api-gateway)** | `4000` | — | Reverse proxy routing, JWT token auth filter, rate limiting, correlation ID propagation |
| **[`user-service`](./user-service)** | `4001` | `railconnect_users` | User profiles, HS512 JWT, AES-GCM TOTP MFA, dynamic RBAC, passenger master list |
| **[`train-catalog-service`](./train-catalog-service)** | `4002` | `railconnect_train_catalogs` | Station catalog, train routes, schedules, coach layouts, dynamic seat pricing |
| **[`booking-service`](./booking-service)** | `4003` | `railconnect_bookings` | 10-digit PNR generation, Tatkal booking rules, booking saga, waitlist queues |
| **[`payment-service`](./payment-service)** | `4004` | `railconnect_payments` | Cashfree & Razorpay gateway integrations, payment signature verification, refunds |
| **[`notification-service`](./notification-service)** | `4005` | `railconnect_notifications` | Multi-channel delivery (Email, SMS, Web Push), user inbox, Kafka event consumer |
| **[`feedback-service`](./feedback-service)** | `4006` | `railconnect_feedbacks` | Train ratings, passenger reviews, sentiment analysis, moderation workflows |
| **[`insight-service`](./insight-service)** | `4007` | `railconnect_insights` | Spring AI conversational concierge, dynamic pricing prediction, delay forecasting |
| **[`simulation-service`](./simulation-service)** | `4008` | `railconnect_simulations` | Real-time train simulation, rolling generation, GPS physics engine, AI Copilot, WebSockets |
| **[`railconnect-common`](./railconnect-common)** | — | — | Shared `ApiResponse<T>` envelopes, global exceptions, correlation tracing context |

---

## 3. Tech Stack

- **Runtime & Frameworks:** Java 25, Spring Boot 4.1.0, Spring Cloud Gateway, Spring Data JPA, Spring Kafka, Spring AI
- **Datastores:** PostgreSQL 16 (isolated schemas per service), Redis 7 (caching & distributed locks), InfluxDB 2.7 (telemetry), Qdrant 1.9 (vector embeddings)
- **Messaging:** Apache Kafka (KRaft mode)
- **Observability:** Prometheus v3.1.0, Grafana 11.4.0, Alertmanager, Kafbat Kafka UI
- **Build & Containers:** Maven 3.9+, Docker & Docker Compose

---

## 4. Quick Start

### Prerequisites
- **JDK 25** (`java -version`)
- **Maven 3.9+** (`mvn -v`)
- **Docker & Docker Compose** (`docker compose version`)

### 1. Configure Environment
```bash
cp .env.example .env
```

### 2. Start Core Infrastructure Containers
```bash
docker compose up -d postgres redis kafka influxdb qdrant prometheus grafana kafka-ui
```

### 3. Build Common Library & Start Services Locally
Because there is no parent `pom.xml`, build the shared library first:
```bash
mvn -f railconnect-common/pom.xml clean install
```

Start the required microservices independently:
```bash
# Terminal 1: User & Auth Service (Port 4001)
mvn -f user-service/pom.xml spring-boot:run

# Terminal 2: Train Catalog Service (Port 4002)
mvn -f train-catalog-service/pom.xml spring-boot:run

# Terminal 3: Simulation Service (Port 4008)
mvn -f simulation-service/pom.xml spring-boot:run

# Terminal 4: API Gateway (Port 4000)
mvn -f api-gateway/pom.xml spring-boot:run
```

---

## 5. Documentation Directory Structure

All technical documentation, guides, and specifications are organized inside [`docs/`](./docs):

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

---

## 6. License
This project is licensed under the [MIT License](LICENSE).
