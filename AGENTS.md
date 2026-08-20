# AGENTS.md

## Project Overview
RailConnect is a distributed railway reservation and transit management platform. This repository (`backend`) contains the backend microservices architecture consisting of 8 independently scaffolded Spring Boot services (API Gateway, User, Train Catalog, Booking, Payment, Notification, Feedback, and Insight).

> **Current State:** The repository is in early scaffolding state (Spring Boot 4.1.0, Java 25). Each service is structured as a standalone Maven project without a root aggregate POM.

---

## Setup Commands

### Prerequisites
- **Java:** JDK 25 (`java -version`)
- **Maven:** Apache Maven 3.9+ (`mvn -v`) or per-service Maven wrappers (`mvnw` / `mvnw.cmd`)
- **Docker:** Docker engine with Docker Compose

### Infrastructure & Containerization
  - **Root Docker Compose:** `docker-compose.yaml` provides unified single-file orchestration for infrastructure (PostgreSQL, Redis, Kafka, Elasticsearch), all 8 microservices, and the full Observability Stack (Prometheus, Grafana, Alertmanager, Kafka UI, Zipkin, Loki, Promtail, Exporters).
  - **Per-Service Dockerfile:** Every microservice includes a dedicated `Dockerfile` for containerization on Java 25.
  - **Postgres Initialization:** `docker/pgsql/init.sql` initializes isolated schemas/databases for all services.

To start the entire platform:
```bash
docker compose up -d
```

### Running Services
Because there is no parent `pom.xml`, each service must be run independently from its respective folder or targeted via `-f`:

```bash
# Navigate to specific service
cd user-service
./mvnw spring-boot:run

# Or run from backend root
mvn -f user-service/pom.xml spring-boot:run
```

*Note on Startup Order:* Discovery (Eureka) and Config Server modules are not yet scaffolded. When added, start Config Server and Discovery Server before dependent business services.

---

## Build Commands

Build individual services using Maven or the bundled wrapper:

```bash
# From service directory
./mvnw clean package

# From backend root targeting a specific module
mvn -f api-gateway/pom.xml clean package
mvn -f booking-service/pom.xml clean package
mvn -f feedback-service/pom.xml clean package
mvn -f insight-service/pom.xml clean package
mvn -f notification-service/pom.xml clean package
mvn -f payment-service/pom.xml clean package
mvn -f train-catalog-service/pom.xml clean package
mvn -f user-service/pom.xml clean package
```

To compile all modules from PowerShell:
```powershell
Get-ChildItem -Directory -Exclude ".idea","docker" | ForEach-Object { mvn -f "$($_.FullName)/pom.xml" compile }
```

---

## Test Commands

### Run Full Test Suite per Service
```bash
# From service directory
./mvnw test

# From backend root
mvn -f user-service/pom.xml test
```

### Run a Single Test Class
```bash
mvn -f user-service/pom.xml test -Dtest=UserServiceApplicationTests
```

### Run a Single Test Method
```bash
mvn -f user-service/pom.xml test -Dtest=UserServiceApplicationTests#contextLoads
```

---

## Lint / Format Commands
- **Status:** Not configured. No Checkstyle, Spotless, or EditorConfig plugins are currently declared in the `pom.xml` files.

---

## Code Style & Architecture Conventions
- **Framework & Runtime:** Java 25, Spring Boot 4.1.0.
- **Boilerplate Reduction:** Lombok (`org.projectlombok:lombok`) configured as annotation processor in compiler plugins across all modules.
- **Service Isolation:** Services do not currently share a `common`/`shared` library module; each service defines its own domain and test dependencies.
- **API Gateway Note:** `api-gateway` is currently configured with `spring-boot-starter-webmvc`. If migrating to reactive Spring Cloud Gateway, WebFlux starter and gateway routing conventions will apply specifically to that module.

---

## Directory Structure

```
backend/
├── api-gateway/              # Entry point / routing service
├── booking-service/          # Ticket reservations and booking workflows
├── feedback-service/         # Customer reviews and ratings
├── insight-service/          # Analytics and AI recommendations
├── notification-service/     # Email/SMS/Push notifications
├── payment-service/          # Payment processing and gateway integrations
├── train-catalog-service/    # Train schedules, routes, and seat availability
├── user-service/             # User authentication and profile management
├── docker/
│   └── pgsql/
│       └── init.sql          # PostgreSQL initialization script
└── docker-compose.yaml       # Backend-wide infrastructure compose file
```

---

## Git Workflow & CI/CD
- **Branching / Commits / PRs:** PRs to `main` run isolated builds, tests, and security scans for changed paths only. Merges to `main` and release tags (`v*.*.*`) build and publish multi-stage Docker images to Docker Hub.
- **CI Pipelines:** GitHub Actions workflows in `.github/workflows/` (`ci.yml`, `reusable-build-service.yml`, `reusable-security-scan.yml`).


---

## Security & Safety Notes
- **Database Migrations:** When Flyway/Liquibase migration scripts are added, never modify applied migration files (`V*.sql`). Always create new versioned migration files for schema changes.
- **Secrets & Credentials:** Do not commit `.env` files, production database passwords, JWT secrets, or third-party API keys into version control. Use environment variable substitution in `application.properties` / `application.yml`.
- **Local Compose Isolation:** `spring-boot-docker-compose` is declared as an optional runtime dependency in each service. Avoid running multiple services simultaneously on default Postgres ports (`5432`) without custom port mappings.

---

## RailConnect Gotchas & Service Divergence

- **Poly-folder Structure:** There is no root `pom.xml`. Commands cannot be run with a simple root `mvn test` across all services unless an aggregator `pom.xml` is introduced or a batch script is used.
- **Future Nested `AGENTS.md` Recommendations:**
  - `insight-service/AGENTS.md`: For Spring AI provider configurations, LLM API keys, model prompt templates, and vector store dependencies.
  - `api-gateway/AGENTS.md`: For routing rules, rate limiting filters, and WebFlux/reactive configuration once Spring Cloud Gateway is wired.
  - `payment-service/AGENTS.md`: For payment gateway sandbox configurations, webhook handlers, and idempotency guarantees.
