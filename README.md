# RailConnect

[![CI Pipeline](https://github.com/railconnect/railconnect-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/railconnect/railconnect-backend/actions/workflows/ci.yml)
[![Java 25](https://img.shields.io/badge/Java-25-orange.svg)](https://jdk.java.net/25/)
[![Spring Boot 4.1.0](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> An enterprise-grade, event-driven railway reservation and transit intelligence platform built with Spring Boot microservices, Apache Kafka, PostgreSQL, Redis, and Spring AI.

---

## 1. Overview

**RailConnect** is a distributed, cloud-native railway reservation and passenger management system designed to handle high-concurrency ticket bookings, Tatkal peak surges, dynamic pricing, multi-channel alerting, and AI-powered journey assistance.

### Key Architectural Capabilities
- **Event-Driven Saga Orchestration**: Asynchronous booking, payment verification, and seat inventory lifecycle coordinated over Apache Kafka.
- **Race-Condition-Free Inventory**: Pessimistic/optimistic locking with 5-minute TTL holds and automated RAC/Waitlist promotion on ticket cancellations.
- **AI Concierge & Predictive Intelligence**: Spring AI tool-calling concierge, real-time dynamic pricing prediction, and corridor delay estimation.
- **Zero-Touch Observability**: Auto-provisioned metrics (Prometheus), distributed traces (Zipkin), centralized logs (Loki/Promtail), and 8 Grafana dashboards.

---

## 2. Architecture & Service Map

```mermaid
graph TD
    Client[Client / Mobile / Web] --> Gateway[API Gateway : 4000]
    Gateway --> UserSvc[User Service : 4001]
    Gateway --> TrainCatalogSvc[Train Catalog Service : 4002]
    Gateway --> BookingSvc[Booking Service : 4003]
    Gateway --> PaymentSvc[Payment Service : 4004]
    Gateway --> NotifSvc[Notification Service : 4005]
    Gateway --> FeedbackSvc[Feedback Service : 4006]
    Gateway --> InsightSvc[Insight AI Service : 4007]

    BookingSvc -.->|Kafka: booking.events| TrainCatalogSvc
    BookingSvc -.->|Kafka: booking.events| NotifSvc
    PaymentSvc -.->|Kafka: payment.events| BookingSvc
    PaymentSvc -.->|Kafka: payment.events| NotifSvc
    FeedbackSvc -.->|Kafka: feedback.events| InsightSvc
```

| Service | Port | Primary Responsibility |
| :--- | :---: | :--- |
| **[`api-gateway`](./api-gateway)** | `4000` | Reverse proxy routing, JWT token auth filter, rate limiting, correlation ID propagation |
| **[`user-service`](./user-service)** | `4001` | User profiles, master passenger list, user travel preferences, addresses, emergency contacts |
| **[`train-catalog-service`](./train-catalog-service)** | `4002` | Station catalog, train schedules, coach configurations, dynamic seat inventory holds |
| **[`booking-service`](./booking-service)** | `4003` | 10-digit PNR generation, Tatkal booking rules, booking saga, tiered cancellation refunds |
| **[`payment-service`](./payment-service)** | `4004` | Payment processing, idempotency locking, payment verification, auto-refunds, webhooks |
| **[`notification-service`](./notification-service)** | `4005` | Multi-channel delivery (Email, SMS, Push, In-app), template engine, user inbox |
| **[`feedback-service`](./feedback-service)** | `4006` | Train reviews, 5-dimension rating breakdown, review moderation, sentiment scoring |
| **[`insight-service`](./insight-service)** | `4007` | Spring AI concierge with tool calling, dynamic pricing prediction, delay estimation |
| **[`railconnect-common`](./railconnect-common)** | — | Shared DTO envelopes (`ApiResponse<T>`), global exceptions, correlation tracing context |

---

## 3. Tech Stack

- **Runtime & Framework**: Java 25, Spring Boot 4.1.0, Spring Cloud Gateway, Spring Data JPA, Spring Kafka, Spring AI
- **Datastores**: PostgreSQL 16 (isolated schemas per service), Redis 7 (AOF caching & distributed locks), Elasticsearch 8.13
- **Messaging**: Apache Kafka (KRaft mode)
- **Observability**: Prometheus v3.1.0, Grafana 11.4.0, Alertmanager v0.27.0, OpenZipkin, Loki 3.0.0, Promtail 3.0.0, Kafbat Kafka UI
- **Build & CI/CD**: Maven 3.9+, Docker Compose, Multi-stage Dockerfiles, GitHub Actions

---

## 4. Quick Start

### Prerequisites
- **JDK 25** (`java -version`)
- **Maven 3.9+** (`mvn -v`)
- **Docker & Docker Compose** (`docker compose version`)

### 1. Clone & Configure Secrets
```bash
git clone https://github.com/railconnect/railconnect-backend.git
cd railconnect-backend

# Copy environment templates
cp .env.example .env
cp api-gateway/.env.example api-gateway/.env
cp user-service/.env.example user-service/.env
cp train-catalog-service/.env.example train-catalog-service/.env
cp booking-service/.env.example booking-service/.env
cp payment-service/.env.example payment-service/.env
cp notification-service/.env.example notification-service/.env
cp feedback-service/.env.example feedback-service/.env
cp insight-service/.env.example insight-service/.env
```

### 2. Build Shared Library
```bash
mvn -f railconnect-common/pom.xml clean install
```

### 3. Start Infrastructure & Observability
```bash
docker compose up -d
```

### 4. Run a Microservice Locally
```bash
# Example: Run User Service
mvn -f user-service/pom.xml spring-boot:run

# Or run API Gateway
mvn -f api-gateway/pom.xml spring-boot:run
```

---

## 5. Web Portals & URLs

| Portal / Service | Local URL | Default Credentials |
| :--- | :--- | :--- |
| **API Gateway** | `http://localhost:4000` | — |
| **Grafana Dashboards** | `http://localhost:3000` | `admin` / `railconnect_admin_pass` |
| **Kafka UI** | `http://localhost:8050` | `admin` / `railconnect_kafka_pass` |
| **Prometheus TSDB** | `http://localhost:9090` | — |
| **Alertmanager** | `http://localhost:9093` | — |
| **Zipkin Traces** | `http://localhost:9411` | — |

---

## 6. Running Tests

Run full test suite per service:
```bash
# Test User Service
mvn -f user-service/pom.xml test

# Test Train Catalog
mvn -f train-catalog-service/pom.xml test

# Test Booking Service
mvn -f booking-service/pom.xml test
```

To compile and verify all modules in PowerShell:
```powershell
Get-ChildItem -Directory | Where-Object { Test-Path "$($_.FullName)/pom.xml" } | ForEach-Object { mvn -f "$($_.FullName)/pom.xml" test-compile }
```

---

## 7. Observability & SLO Dashboards

Pre-provisioned Grafana dashboards are located in [`observability/grafana/dashboards/`](./observability/grafana/dashboards):
1. **Platform Overview**: Request throughput, HTTP 5xx error rate, P95 latency, microservice health.
2. **Service JVM & HTTP**: Templated memory heap, garbage collection pauses, status breakdown per service.
3. **Booking Saga**: Ticket creation rate, P95 time-to-PNR, seat hold expirations, compensations.
4. **Payment & Refunds**: Success vs. failure rates, refund velocity, gateway verification latency.
5. **Kafka Event Streams**: Topic throughput, consumer group lag, dead-letter queue (DLQ) depth.
6. **Infrastructure Health**: PostgreSQL active connection pool, Redis cache hit rate, container CPU/RAM.
7. **Insight AI & Analytics**: AI concierge chat throughput, token latency, dynamic pricing predictions.
8. **SLO Targets**: Visual compliance for Availability (≥99.9%), Error Rate (<1.0%), Search P95 (<2s), Booking P95 (<5s).

---

## 8. CI/CD Pipeline

The GitHub Actions workflow in [`.github/workflows/`](./.github/workflows) provides:
- **Path-Filtered Fan-Out**: Runs builds and tests only for services with code changes (`dorny/paths-filter`).
- **Container Vulnerability Scanning**: Integrated Trivy scans for high/critical vulnerabilities.
- **Docker Hub Publishing**: Multi-stage immutable image tagging (`:<short-sha>`, `:latest`, `:<semver>`, `:stable`) on merges to `main` and release tags.

---

## 9. Directory Structure

```
backend/
├── .github/workflows/        # CI/CD reusable pipelines (ci.yml, reusable-build-service.yml)
├── api-gateway/              # Port 4000: Gateway router, JWT auth filter, rate limiter
├── booking-service/          # Port 4003: PNR generation, Tatkal booking rules, cancellations
├── feedback-service/         # Port 4006: Train reviews, ratings, sentiment heuristic
├── insight-service/          # Port 4007: Spring AI concierge, dynamic pricing, delay predictions
├── notification-service/     # Port 4005: Multi-channel notifications (Email, SMS, Push, In-app)
├── payment-service/          # Port 4004: Payment processing, sandbox adapters, refunds, webhooks
├── train-catalog-service/    # Port 4002: Stations, schedules, coaches, dynamic seat inventory
├── user-service/             # Port 4001: Profiles, passenger lists, travel preferences
├── railconnect-common/       # Shared DTOs, global exceptions, correlation tracing context
├── observability/            # Prometheus, Grafana dashboards, Alertmanager, Loki, Promtail
├── docker/
│   └── pgsql/init.sql        # Multi-database PostgreSQL initialization script
├── docker-compose.yaml       # Platform orchestration compose file
└── README.md
```

---

## 10. Contributing & Branching

- **Branching**: Branch off `main` using feature branches (`feature/feature-name` or `fix/bug-name`).
- **PRs**: Open PR against `main`. All unit tests, integration tests, and security scans in CI must pass before merging.
- **Code Standards**: Java 25 records, Spring Boot conventions, and correlation ID propagation across all microservice boundaries (see [`AGENTS.md`](./AGENTS.md)).

---

## 11. License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
