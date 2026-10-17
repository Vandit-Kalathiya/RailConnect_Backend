# AGENTS.md

## Project Overview
RailConnect is an enterprise distributed railway reservation, operations, and real-time transit simulation platform. This repository (`backend`) contains the backend microservices architecture consisting of 9 independently scaffolded Spring Boot services (API Gateway, User, Train Catalog, Booking, Payment, Notification, Feedback, Insight, and Simulation).

> **Current State:** Spring Boot 4.1.0, Java 25. Microservices can be run independently as Maven projects or orchestrated via Docker Compose.

---

## Service Catalogue

| Service | Port | Database / Schema | Purpose |
| :--- | :--- | :--- | :--- |
| **api-gateway** | 4000 | — | Unified API gateway, routing, rate limiting |
| **user-service** | 4001 | `railconnect_users` | Authentication, JWT, MFA, profile management |
| **train-catalog-service** | 4002 | `railconnect_train_catalogs` | Static train routes, schedules, stations, and seat pricing |
| **booking-service** | 4003 | `railconnect_bookings` | PNR reservations, ticket lifecycle, RAC/WL queues |
| **payment-service** | 4004 | `railconnect_payments` | Payment processing, Cashfree/Razorpay webhooks, refunds |
| **notification-service** | 4005 | `railconnect_notifications` | Email, SMS, Web Push, Kafka event consumer |
| **feedback-service** | 4006 | `railconnect_feedbacks` | Ratings, reviews, sentiment analysis |
| **insight-service** | 4007 | `railconnect_insights` | BI analytics, demand forecasting, ML models |
| **simulation-service** | 4008 | `railconnect_simulations` | Real-time railway operations, train generation, dispatching, AI Copilot, RAG, WebSockets |

---

## Setup Commands

### Prerequisites
- **Java:** JDK 25 (`java -version`)
- **Maven:** Apache Maven 3.9+ (`mvn -v`) or per-service Maven wrappers (`mvnw` / `mvnw.cmd`)
- **Docker:** Docker engine with Docker Compose

### Infrastructure & Containerization
- **Root Docker Compose:** `docker-compose.yaml` provides unified orchestration for core infrastructure (PostgreSQL, Redis, Kafka, Elasticsearch, InfluxDB, Qdrant), all 9 microservices, and Observability (Prometheus, Grafana, Kafka UI).
- **Per-Service Dockerfile:** Every microservice includes a dedicated `Dockerfile` for containerization on Java 25.
- **Postgres Initialization:** `docker/pgsql/init.sql` initializes isolated databases for all 9 services.

To start the infrastructure:
```bash
docker compose up -d
```

### Running Services Locally
Because there is no parent `pom.xml`, each service must be run independently:

```bash
# Running simulation-service
mvn -f simulation-service/pom.xml spring-boot:run

# Running other services
mvn -f user-service/pom.xml spring-boot:run
mvn -f train-catalog-service/pom.xml spring-boot:run
```

---

## Build & Test Commands

Build individual services using Maven:

```bash
# Package specific module
mvn -f simulation-service/pom.xml clean package

# Run tests
mvn -f simulation-service/pom.xml test

# Run a specific test class
mvn -f simulation-service/pom.xml test -Dtest=SimulationEngineIntegrationTest
```

To compile all modules from PowerShell:
```powershell
Get-ChildItem -Directory -Exclude ".idea","docker","observability" | ForEach-Object { mvn -f "$($_.FullName)/pom.xml" compile }
```

---

## Simulation Service Architecture Highlights

The `simulation-service` (port 4008) is the core operational engine of RailConnect:
- **Domain State Machine:** 17-state lifecycle transition model (`TrainLifecycleState`).
- **Graph Pathfinding:** `RailwayNetworkGraph` with Dijkstra shortest-path pathfinding and topology validation.
- **Train Generation Engine:** Rolling horizon generation (`ON`, `OFF`, `DRY_RUN` preview), coach composition rules, reproducible seat generation, and priority-ordered conflict resolution.
- **Simulation Clock:** Virtual time acceleration (1.0x to 60.0x), pause, resume, reset, and smooth scaling.
- **Physics-Based Position Engine:** Speed profiles (15% acceleration, 70% cruise, 15% deceleration), GPS coordinate interpolation.
- **Dispatch Engine & Command Bus:** Sealed `Command` bus with optimistic locking, `JunctionArbiter`, `HeadwayValidator`, and `DelayEngine` with parent-child cascaded delay propagation.
- **Event Backbone & Time-Series:** Kafka publishing (`simulation.train.state`, `simulation.delay.event`, `simulation.dispatch.decision`, `simulation.clock.tick`), InfluxDB high-frequency telemetry points, STOMP/WebSocket broadcasting.
- **Semantic Memory & AI Copilot:** Qdrant dense vector store, `DispatchRAGService`, `AIDispatchAdvisor`, **Deterministic Safety Validator** (enforcing *"AI Never Bypasses Determinism"* by blocking priority inversions), and severity-based Autopilot routing.
- **Passenger Experience:** Live Station Display Boards (Arrivals/Departures with real-time delays & platform assignments), passenger disruption alerts, and dynamic seat inventory & occupancy summaries.
- **Operations Analytics:** On-Time Performance (OTP) breakdowns, physics-based energy estimation (traction + 20% regenerative braking recovery + SEC + CO2 saved), post-mortem bottleneck analysis, and multi-scenario comparison deltas.

---

## Directory Structure

```
backend/
├── api-gateway/              # Port 4000: Entry point & routing
├── booking-service/          # Port 4003: Ticket reservations & PNR
├── feedback-service/         # Port 4006: Customer reviews & ratings
├── insight-service/          # Port 4007: Analytics & demand models
├── notification-service/     # Port 4005: Email/SMS/Push alerts
├── payment-service/          # Port 4004: Payment gateway integrations
├── simulation-service/       # Port 4008: Real-time simulation, generation, AI Copilot, dispatch
├── train-catalog-service/    # Port 4002: Schedules, routes, catalog
├── user-service/             # Port 4001: Auth, MFA, profiles
├── docker/
│   └── pgsql/
│       └── init.sql          # Multi-database PostgreSQL initialization
├── observability/            # Prometheus, Grafana dashboards, Alertmanager
└── docker-compose.yaml       # Backend-wide infrastructure compose file
```

---

## Security & Safety Notes
- **Deterministic AI Safety:** AI dispatch recommendations are strictly advisory and MUST pass through `DeterministicSafetyValidator` before execution.
- **Database Migrations:** Never modify applied Flyway migration scripts (`V1`–`V4`). Add new `V5__*.sql` for future schema enhancements.
- **Credentials:** Use environment variables for secrets (`application.properties` parameterization).
