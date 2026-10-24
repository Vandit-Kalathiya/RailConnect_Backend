# AGENTS.md

Guidance for AI coding agents (and humans) working in the RailConnect **backend** repository.

---

## 1. What this repository is

RailConnect is an enterprise railway reservation, operations, and real-time transit simulation platform.

This repo contains the **backend only**: 9 independently built Spring Boot services plus 1 shared library.

| Property | Value |
| :--- | :--- |
| Language / Runtime | Java 25 (JDK 25 required) |
| Framework | Spring Boot `4.1.0`, Spring Cloud `2025.1.2`, Spring AI (simulation + insight) |
| Build | Maven, **no parent `pom.xml`**, one build per module |
| Shared lib | `railconnect-common` `1.0.0-SNAPSHOT` |
| Service version | `0.0.1-SNAPSHOT` |
| Config format | `application.yml` (most services), `application.properties` (simulation-service) |
| DB | PostgreSQL 16, isolated database per service, Flyway migrations |
| Async / events | Kafka, InfluxDB (telemetry), Qdrant (vector store) |
| Frontend | **Not in this repo** |

---

## 2. Hard rules (do not break these)

1. **Never modify an applied Flyway migration.** Migrations `V1..Vn` are immutable once merged. Add `V(n+1)__description.sql` instead.
2. **Never commit `.env`.** It is gitignored. Add new variables to `.env.example` with a safe placeholder, and read them via `${ENV_VAR:default}` in config.
3. **Never remove the Deterministic Safety Validator from the AI dispatch path.** AI output is advisory. `DeterministicSafetyValidator` must gate every recommendation before execution.
4. **Do not introduce a parent `pom.xml`** or convert this into a single-module build. Each service must stay independently runnable.
5. **Build `railconnect-common` before any service.** Failures that look like "cannot resolve `com.railconnect.common:1.0.0-SNAPSHOT`" are almost always a missing `install`.
6. **Do not hand-edit generated or build output.** No edits inside `target/`, `.idea/`, `.git/`, or any `*.class`.
7. **Always go through the API Gateway contract.** If you add an endpoint, decide explicitly whether it is public or protected, and update `GatewayRoutesConfig` if it needs a new path prefix.
8. **Keep the `ApiResponse<T>` envelope.** Do not return bare DTOs from controllers.
9. **Write files as UTF-8.** Several existing docs contain mojibake from a bad encoding round-trip. Do not copy those characters forward.
10. **Windows shell is PowerShell.** All example commands below assume `pwsh` / PowerShell 7+ from the repo root.

---

## 3. Repository layout

```
backend/
├── api-gateway/              # Port 4000 - edge routing, CORS, auth filter, OpenAPI aggregation
├── user-service/             # Port 4001 - auth, JWT, MFA, users, roles
├── train-catalog-service/    # Port 4002 - stations, trains, schedules, inventory, seat allocation
├── booking-service/          # Port 4003 - PNR, ticket lifecycle, RAC/WL
├── payment-service/          # Port 4004 - Razorpay/Cashfree, webhooks, refunds, outbox
├── notification-service/     # Port 4005 - email, SMS, push, Kafka consumer, STOMP broker
├── feedback-service/         # Port 4006 - ratings, reviews, sentiment
├── insight-service/          # Port 4007 - analytics, forecasting, AI chat, engagement
├── simulation-service/       # Port 4008 - simulation engine, dispatch, AI copilot, telemetry
├── railconnect-common/       # Shared library: DTOs, exceptions, security, filters, Kafka topics
├── docker/
│   └── pgsql/init.sql        # Creates the 8 per-service databases
├── observability/            # Prometheus config, Grafana dashboards, Alertmanager
├── docs/                     # Architecture, runbooks, specs, seed data, Postman collection
├── scripts/                  # DB init + data feeder + seed runners (PowerShell / Python)
├── .github/workflows/        # CI: path-filtered fan-out build + reusable per-service workflow
├── docker-compose.yaml       # INFRA ONLY (see section 6)
└── .env.example              # Full environment variable catalogue
```

`railconnect-common` is the only module **without** a `mvnw` wrapper and **without** a `Dockerfile`. All 9 services have both.

---

## 4. Service catalogue

| Service | Port | Database | Gateway path prefixes | Responsibility |
| :--- | :--- | :--- | :--- | :--- |
| **api-gateway** | 4000 | none | all | Routing, CORS, JWT validation filter, rate limiting, `/v3/api-docs/*` aggregation |
| **user-service** | 4001 | `railconnect_users` | `/api/v1/auth/**`, `/api/v1/users/**`, `/api/v1/roles/**` | Registration, login, JWT issue/refresh, MFA (AES-GCM), profiles, RBAC |
| **train-catalog-service** | 4002 | `railconnect_train_catalogs` | `/api/v1/trains`, `/stations`, `/availability`, `/inventory`, `/waitlist`, `/rac`, `/catalog`, `/seat-allocations` | Master data, schedules, seat inventory, allocation engine |
| **booking-service** | 4003 | `railconnect_bookings` | `/api/v1/bookings/**` | PNR lifecycle, cancellation, RAC/WL queues |
| **payment-service** | 4004 | `railconnect_payments` | `/api/v1/payments/**` | Provider orchestration, webhooks, refunds, idempotency, outbox |
| **notification-service** | 4005 | `railconnect_notifications` | `/api/v1/notifications/**`, `/ws-notify` | Email/SMS/push, Kafka consumer, DLQ, STOMP |
| **feedback-service** | 4006 | `railconnect_feedbacks` | `/api/v1/feedback/**` | Reviews, ratings, sentiment |
| **insight-service** | 4007 | `railconnect_insights` | `/api/v1/ai/**`, `/api/v1/recommendations/**` | BI, demand forecasting, AI chat memory, engagement |
| **simulation-service** | 4008 | `railconnect_simulations` | `/api/v1/simulations`, `/simulation`, `/dispatch`, `/copilot`, `/analytics`, `/passenger`, `/ws/simulation` | Simulation engine, train generation, dispatch, AI copilot, telemetry |

Gateway path prefixes are authoritative in
`api-gateway/src/main/java/com/railconnect/api_gateway/config/GatewayRoutesConfig.java`.
Read that file before adding routes. Do not guess prefixes.

### Databases

All 8 service databases are created by `docker/pgsql/init.sql` (Docker) or `scripts/init-local-db.ps1` (local PostgreSQL).
There is **no** `railconnect_*` database for `api-gateway`.

### Flyway migration state

| Service | Migrations |
| :--- | :--- |
| user-service | `V1` init, `V2` auth/credentials, `V3` operations+analyst roles, `V4` role metadata |
| train-catalog-service | `V1` init, `V2` intelligent seat allocation |
| booking-service | `V1` init |
| payment-service | `V1` init, `V2` orchestration, `V3` drop provider-log FKs |
| notification-service | `V1` init |
| feedback-service | `V1` init |
| insight-service | `V1` init, `V2` proactive insights, `V3` engagement, `V4` Spring AI chat memory |
| simulation-service | `V1` init, `V2` generation engine, `V3` delay+dispatch, `V4` operational incidents, `V5` remove duplicate catalog tables |

Next migration number = highest existing + 1. Never reuse a number, never edit an applied one.

---

## 5. Shared library: `railconnect-common`

Every service depends on it. Treat it as a public contract: changes are cross-cutting and require rebuilding all consumers.

| Package | Contents |
| :--- | :--- |
| `annotation` | `@RequireAuthenticated`, `@RequireAdmin`, `@RequireRoles` |
| `aspect` | `SecurityAuthorizationAspect` (enforces the annotations above) |
| `config` | `CommonSecurityAutoConfiguration`, `CommonWebAutoConfiguration` (registered via `META-INF/spring/...AutoConfiguration.imports`) |
| `constant` | `KafkaTopics`, `SecurityConstants` |
| `context` | `UserContext`, `CorrelationContext` (ThreadLocal request identity) |
| `dto` | `ApiResponse<T>`, `ApiError`, `PageResponse<T>`, `RealtimePushMessage` |
| `event` | `EventEnvelope`, `auth` and `insight` payload/type enums |
| `exception` | `BaseException`, `GlobalExceptionHandler`, `ResourceNotFoundException`, `ForbiddenException`, `BusinessRuleException`, `SeatUnavailableException`, `PaymentException`, `HoldExpiredException`, and others |
| `feign` | `CorrelationIdFeignInterceptor`, `UserContextFeignInterceptor` |
| `filter` | `CorrelationIdFilter`, `RequestLoggingFilter`, `UserContextFilter` |

### Response envelope

```java
ApiResponse.success(data, "message", correlationId)
ApiResponse.error("CODE", "message", correlationId)
```

Fields: `success`, `message`, `data`, `error{code,message}`, `timestamp`, `correlationId`.
Do not invent a second response shape.

### Propagated headers (`SecurityConstants`)

| Header | Meaning |
| :--- | :--- |
| `X-Correlation-Id` | Request trace id, generated at the edge if absent |
| `X-User-Id` | Authenticated user id injected by the gateway |
| `X-User-Roles` | Comma-separated roles |
| `X-User-Email` | Authenticated email |
| `X-Mfa-Verified` | MFA completion flag |
| `X-Device-Id` | Client device identifier |

### Roles (`SecurityConstants`)

`ROLE_USER`, `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER`, `ROLE_STATION_MASTER`, `ROLE_SUPPORT`, `ROLE_ANALYST`, `ROLE_SYSTEM`.

### Kafka topics (`KafkaTopics` + simulation `TopicConstants`)

Business topics: `auth.events`, `user.events`, `booking.events`, `payment.events`, `inventory.events`, `notification.events`, `review.events`, `feedback.events`, `insight.events`, `payment.webhook.events`.
DLQs: `notification.dlq`, `booking.dlq`, `payment.dlq`.
Simulation topics: `simulation.train.state`, `simulation.delay.event`, `simulation.dispatch.decision`, `simulation.clock.tick`.

Always reference the constants class. Never inline a topic string.

---

## 6. Infrastructure and local startup

### Important: `docker-compose.yaml` does not start PostgreSQL or the services

Active containers in `docker-compose.yaml`:

`redis`, `kafka`, `elasticsearch`, `influxdb`, `qdrant`, `prometheus`, `grafana`, `kafka-ui`, `railconnect-network`

`postgres`, `alertmanager`, `loki`, `promtail`, and all 9 service definitions are **commented out**.
Consequently `docker compose up -d postgres` does **nothing**. Use one of these instead:

- **Option A (recommended for dev):** run PostgreSQL locally (or any reachable instance), then run `.\scripts\init-local-db.ps1`.
- **Option B:** uncomment the `postgres` block in `docker-compose.yaml` before bringing it up.

Do not "fix" this by deleting the commented blocks. They are intentional scaffolding.

### Startup sequence

```powershell
# 0) Copy the env template once, then fill in real values
Copy-Item .env.example .env

# 1) Start infra containers (no database, no services)
docker compose up -d

# 2) Create the 8 databases (local PostgreSQL path)
.\scripts\init-local-db.ps1

# 3) Install the shared library FIRST
mvn -f railconnect-common/pom.xml clean install -DskipTests

# 4) Start services in dependency-friendly order
mvn -f user-service/pom.xml spring-boot:run
mvn -f train-catalog-service/pom.xml spring-boot:run
mvn -f booking-service/pom.xml spring-boot:run
mvn -f payment-service/pom.xml spring-boot:run
mvn -f notification-service/pom.xml spring-boot:run
mvn -f feedback-service/pom.xml spring-boot:run
mvn -f insight-service/pom.xml spring-boot:run
mvn -f simulation-service/pom.xml spring-boot:run
mvn -f api-gateway/pom.xml spring-boot:run
```

### Seed data (after train-catalog-service is up on 4002)

```powershell
.\scripts\feed_railconnect_data.ps1 -CatalogBaseUrl "http://localhost:4002"
# or cross-platform
python scripts/feed_railconnect_data.py
# or direct SQL
.\scripts\seed_simulation_data.ps1 -Database "railconnect_simulations"
```

---

## 7. Configuration

- Services load `.env` automatically via
  `spring.config.import=optional:file:../.env[.properties],optional:file:.env[.properties]`.
  So a service started from its own directory reads the **repo-root** `.env`.
- Every value must be resolvable without `.env`, using `${ENV:default}` chains, e.g.:

```yaml
spring:
  datasource:
    url: ${PAYMENT_SERVICE_DB_URL:${DB_URL:jdbc:postgresql://localhost:5432/railconnect_payments}}
server:
  port: ${PAYMENT_SERVICE_PORT:${SERVER_PORT:4004}}
```

- New env variables: add to `.env.example` **and** to the service config with a default.
- Per-service DB URL variables follow the pattern `<SERVICE>_SERVICE_DB_URL`, ports `<SERVICE>_SERVICE_PORT`.
- Never hardcode credentials, API keys, or webhook secrets.
- `spring.jpa.hibernate.ddl-auto=validate` everywhere. Schema comes from Flyway only.

---

## 8. Build and test commands

No parent POM. Always target a module.

```powershell
# Shared library install (required first, and after any change to it)
mvn -f railconnect-common/pom.xml clean install -DskipTests

# Package one service
mvn -f simulation-service/pom.xml clean package

# Run tests for one service
mvn -f simulation-service/pom.xml test

# Single test class
mvn -f simulation-service/pom.xml test -Dtest=SimulationEngineIntegrationTest

# Single test method
mvn -f simulation-service/pom.xml test -Dtest=SimulationEngineIntegrationTest#shouldAdvanceClock

# Compile every module (skips docs/scripts/observability)
Get-ChildItem -Directory -Exclude ".idea","docker","observability","docs","scripts",".github" |
  ForEach-Object { mvn -f "$($_.FullName)/pom.xml" clean install -DskipTests }

# Quick regression across all services after a common change
Get-ChildItem -Directory -Exclude ".idea","docker","observability","docs","scripts",".github" |
  ForEach-Object { mvn -f "$($_.FullName)/pom.xml" test }
```

Maven wrappers (`.\mvnw.cmd`) exist in all services; `mvn` is used above for brevity.

---

## 9. Coding conventions

### Package layout

Standard layered services (`user`, `train-catalog`, `booking`, `payment`, `notification`, `feedback`, `insight`):

```
com.railconnect.<service>
├── controller/     REST endpoints only, no business logic
├── service/        business logic, transactions
├── repository/     Spring Data JPA
├── entity/         JPA entities
├── dto/            request/response records or classes
├── event/          Kafka publishers/consumers, payloads
└── config/         @Configuration, security, OpenAPI, Kafka, Redis
```

Feature-module additions: `auth/` (user-service), `allocation/` (train-catalog-service), `engagement/`, `ai/` (insight-service).

`simulation-service` is domain-oriented and intentionally different:

```
com.railconnect.simulation_service
├── domain/          network, train, simulation state, exceptions
├── simulation/      clock, engine, delay, position, occupancy, state
├── scheduling/      generator, conflict, timetable, run
├── dispatch/        actions (CommandBus), priority, rules
├── ai/              copilot, rag, routing, safety, model
├── analytics/       otp, energy, postmortem
├── passenger/       display, inventory, notification
├── events/          publishers + TopicConstants
├── telemetry/       InfluxDB
├── websocket/       STOMP config + publisher
├── client/          train-catalog Feign client + fallback DTOs
└── infrastructure/  bootstrap + persistence repositories
```

Match the module you are editing. Do not restructure `simulation-service` into generic `controller/service/repository` layers.

### General rules

- Constructor injection only. No `@Autowired` field injection.
- `record` for immutable DTOs; classes with Lombok for entities.
- Bean validation on request DTOs (`@Valid`, `@NotBlank`, `@Email`, `@Min`, ...).
- Throw domain exceptions from `railconnect-common` or the service's own exception package; let `GlobalExceptionHandler` map them. Do not build error responses inline.
- Log with SLF4J placeholders. Never log secrets, tokens, full PAN, or MFA keys.
- Do not use `System.out.println`.
- Keep controllers thin: validate, delegate, wrap in `ApiResponse`.
- Sequences and constraints belong in Flyway migrations, not in code.
- Prefer `Instant` and UTC. No `LocalDateTime.now()` without a clock abstraction.

---

## 10. API conventions

- Base path: `/api/v1/...`
- All responses wrapped in `ApiResponse<T>`; paged data in `PageResponse<T>`.
- Forward `X-Correlation-Id` on every outbound call (Feign interceptors already do this for service-to-service).
- HTTP semantics: `201` create, `200` read/update, `204` delete, `400` validation, `401` unauthenticated, `403` authorized-but-forbidden, `404` missing, `409` conflict/business rule, `422` unprocessable, `429` rate limited, `500` unexpected.
- Add OpenAPI annotations (`@Operation`, `@Tag`, `@Parameter`) on new endpoints. Gateway aggregates `/v3/api-docs/<service>`.
- WebSocket: `/ws-notify` (notification), `/ws/simulation` (simulation). Gateway strips `Origin` on those routes so downstream CORS does not double-set headers. Do not re-add CORS config in the downstream WebSocket handlers.

---

## 11. Security

- JWT is validated at the gateway; downstream services trust the injected `X-User-*` headers.
- Inside a service, authorization is annotation driven:
  `@RequireAuthenticated`, `@RequireAdmin`, `@RequireRoles({...})`, enforced by `SecurityAuthorizationAspect`.
- Use `UserContext` to read the caller. Do not re-parse tokens in controllers.
- Payment webhooks must verify provider signatures and be idempotent. Never trust a webhook body without signature validation.
- Rate limiting and CORS live in `api-gateway`. Do not duplicate them per service.
- Secrets come from env only. `.env` stays gitignored; `.env.example` stays placeholder-only.

---

## 12. Testing conventions

| Service | Test files (baseline) |
| :--- | :--- |
| simulation-service | ~32 |
| payment-service | ~15 |
| train-catalog-service | ~14 |
| user-service | ~12 |
| insight-service | ~10 |
| api-gateway | ~5 |
| notification-service | ~5 |
| booking-service | ~3 |
| feedback-service | ~3 |

- Frameworks: JUnit 5, Mockito, AssertJ, Spring Boot Test, H2 for DB-backed tests, jqwik for property-based tests (train-catalog), Testcontainers `1.21.4` available.
- Integration tests use `@SpringBootTest` + `@ActiveProfiles("test")` and the module's `src/test/resources/application-test.yml` (simulation uses `application-test.properties`).
- Unit tests use `@ExtendWith(MockitoExtension.class)` and avoid Spring context.
- Do not add a new test profile without adding its resource file. `api-gateway` has no test profile file.
- No test may depend on a live Kafka, InfluxDB, or Qdrant instance. Mock or stub.
- When changing `railconnect-common`, run tests for the affected services, not just the library.

```powershell
mvn -f payment-service/pom.xml test
mvn -f train-catalog-service/pom.xml test -Dtest=AllocationPropertyBasedTests
```

---

## 13. Simulation service deep dive

The operational core. Read `docs/simulation/AI_COPILOT_AND_RAG.md` and `docs/architecture/SIMULATION_ARCHITECTURE.md` before large changes.

| Concern | Key classes |
| :--- | :--- |
| Lifecycle state machine | `domain.train.TrainLifecycleState` (17 states), `simulation.state.TrainRuntimeManager` |
| Network graph | `domain.network.RailwayNetworkGraph` (Dijkstra shortest path, topology validation) |
| Train generation | `scheduling.generator.TrainGenerationService`, `GenerationHorizonCalculator`, `RouteGenerator`; modes `ON` / `OFF` / `DRY_RUN` |
| Conflicts | `scheduling.conflict.ConflictValidator`, `ConflictResolver`, strategies `ChangePlatform`, `ShiftDeparture`, `ChangeHaltDuration` |
| Clock | `simulation.clock.DefaultSimulationClock` (1.0x to 60.0x, pause/resume/reset) |
| Position | `simulation.position.PositionEngine`, `SpeedProfile` (15% accel, 70% cruise, 15% decel), GPS interpolation |
| Occupancy | `simulation.occupancy.PlatformManager`, `TrackManager` |
| Delays | `simulation.delay.DelayEngine` with parent-child cascaded propagation |
| Dispatch | `dispatch.Dispatcher`, `PriorityEngine`, `HeadwayValidator`, `JunctionArbiter`, sealed `Command` + `CommandBus` |
| AI copilot | `ai.copilot.AIDispatchAdvisor`, `ai.rag.DispatchRAGService`, `ai.routing.DecisionRouter` |
| AI safety | `ai.safety.DeterministicSafetyValidator` (blocks priority inversions) |
| Analytics | `analytics.otp.OTPAnalyticsService`, `analytics.energy.EnergyAnalyticsService`, `analytics.postmortem.PostMortemEngine` |
| Passenger | `passenger.display.StationDisplayBoardService`, `passenger.notification.PassengerNotificationService`, `passenger.inventory.SeatInventorySynchronizer` |
| Events | `events.KafkaSimulationEventPublisher` on the 4 simulation topics |
| Telemetry | `telemetry.InfluxTelemetryService` (toggle via `INFLUXDB_ENABLED`) |
| Realtime | `websocket.SimulationWebSocketPublisher`, `WebSocketConfig` |

Non-negotiables specific to this service:

- **AI never bypasses determinism.** `AIDispatchAdvisor` output is a recommendation. It must be validated by `DeterministicSafetyValidator` and routed by `DecisionRouter` before any command is dispatched.
- **Dispatch commands are the only mutation path** for priority, platform, hold, release, delay injection, and conflict resolution. Do not mutate runtime state directly from controllers.
- **Optimistic locking is enforced** on dispatch commands. Handle conflict retries explicitly, do not swallow `OptimisticLockException`.
- **Delay propagation is directional and cascading.** A parent train's delay must flow to children; do not flatten this into a single global delay.
- **Telemetry writes are best-effort.** InfluxDB failure must never fail a dispatch decision. Qdrant being down must degrade AI features, not the deterministic engine.
- `SimulationDataInitializer` warms Qdrant on boot. It must remain idempotent.

---

## 14. Documentation map

| Path | Use it for |
| :--- | :--- |
| `docs/RUNBOOK_DATA_INITIALIZATION.md` | End-to-end setup, seed, verification (note: its `docker compose up -d postgres` step is stale, see section 6) |
| `docs/operations/DATA_INITIALIZATION_RUNBOOK.md` | Data init operations detail |
| `docs/operations/OBSERVABILITY_AND_MONITORING.md` | Metrics, dashboards, alerting |
| `docs/architecture/SYSTEM_ARCHITECTURE.md` | Platform-wide architecture |
| `docs/architecture/SIMULATION_ARCHITECTURE.md` | Simulation internals |
| `docs/simulation/AI_COPILOT_AND_RAG.md` | Copilot, RAG, safety validation |
| `docs/simulation/SIMULATION_USER_GUIDE.md` | Operator-facing behaviour |
| `docs/security/AUTHENTICATION_AND_MFA.md` | JWT, MFA flows |
| `docs/security/RBAC_SPECIFICATION.md` | Roles and permissions |
| `docs/api/API_INTEGRATION_GUIDE.md` | Client integration contract |
| `docs/RAILCONNECT_SIMULATION_MASTER_SPEC.md` | Simulation master spec |
| `docs/notion_specs/` | Original product specs and ADRs (`22_17 Architecture Decision Records ADR-SIM.md`) |
| `docs/data/*.json`, `docs/data/seed_data.sql` | Seed datasets (stations, trains, junctions, platforms, incidents, Qdrant memory) |
| `docs/RailConnect_Simulation_Service.postman_collection.json` | Importable simulation API collection |

Update the relevant doc when behaviour changes. Do not leave a doc describing behaviour that no longer exists.

---

## 15. Observability

- Actuator on every service: `management.endpoints.web.exposure.include=health,info,metrics,prometheus`.
- Health: `http://localhost:<port>/actuator/health`.
- Prometheus scrapes services behind the gateway; config in `observability/`.
- Grafana dashboards in `observability/` (port 3001 locally).
- Kafka UI on port 8080 for topic and consumer-lag inspection.
- Structured logs include the correlation id. New filters/logging must respect `RequestLoggingFilter` conventions.
- Do not add logging that dumps full request bodies of auth, payment, or MFA endpoints.

---

## 16. CI/CD

`.github/workflows/ci.yml`:

1. `detect-changes` uses `dorny/paths-filter` path fan-out. Any change under `railconnect-common/**` triggers **every** service build.
2. Each service job calls `./.github/workflows/reusable-build-service.yml` with `service-name`, `service-path`, `docker-repo`.
3. The reusable workflow runs `mvn -f railconnect-common/pom.xml clean install -DskipTests`, then `mvn -f <service>/pom.xml clean package`, builds the Docker image, runs a **non-blocking** Trivy scan, and pushes to Docker Hub on `main` and `v*.*.*` tags.

Known gaps (do not assume coverage):

- **`simulation-service` has no build job** in `ci.yml`, so it is not built, scanned, or pushed by CI. Verify it locally before merging simulation changes.
- Test execution in CI is whatever the `package` phase runs; there is no separate `test` job or coverage gate.

---

## 17. Common task recipes

### Add a new endpoint to an existing service

1. Add/adjust the DTO (with validation).
2. Add the controller method returning `ApiResponse<T>`.
3. Implement in the service layer with `@Transactional` where writes occur.
4. Reuse a `railconnect-common` exception; add a service-local one only if genuinely new.
5. Add a unit test (Mockito) and, if persisted, an integration test.
6. If a new path prefix is needed, add a route in `GatewayRoutesConfig`.
7. Update `docs/api/API_INTEGRATION_GUIDE.md` if it is client-facing.

### Add a database column

1. Create `V<n+1>__<description>.sql` in that service's `src/main/resources/db/migration/`.
2. Update the entity.
3. Update any DTO and mapper.
4. Add/extend a test that boots the context against H2, or a repository test.
5. Never edit `V1..Vn`.

### Add a Kafka event

1. Add/reuse a topic constant in `KafkaTopics` (or simulation `TopicConstants`).
2. Define the payload in `railconnect-common` `event/` if it crosses services.
3. Wrap in `EventEnvelope`; keep `spring.json.add.type.headers=false` and deserialize with the configured `ErrorHandlingDeserializer`.
4. Publish after the transaction commits where correctness matters (outbox pattern is used in payment-service).
5. Provide a DLQ path for the consuming service.

### Change `railconnect-common`

1. Make the change, keep it backward compatible when possible.
2. `mvn -f railconnect-common/pom.xml clean install`.
3. Rebuild and test every consuming service.
4. Note the change in the PR description; it affects all 9 services.

### Add a new role

1. Add the constant to `SecurityConstants`.
2. Update `docs/security/RBAC_SPECIFICATION.md`.
3. Add a Flyway migration if role metadata is stored (see user-service `V4`).
4. Update the gateway/authorization filters if the role needs different path access.

---

## 18. Do / Don't

| Do | Don't |
| :--- | :--- |
| Build `railconnect-common` first | Assume a parent POM exists |
| Add `V(n+1)__*.sql` for schema change | Edit `V1..Vn` migrations |
| Wrap responses in `ApiResponse<T>` | Return raw entities or DTOs |
| Use `KafkaTopics` / `TopicConstants` | Inline topic strings |
| Validate AI output through `DeterministicSafetyValidator` | Execute AI recommendations directly |
| Read config from env with defaults | Hardcode URLs, ports, secrets |
| Update `.env.example` for new vars | Commit `.env` |
| Match the existing package layout | Restructure `simulation-service` |
| Run the target module's tests | Claim "all green" without running them |
| Keep docs in sync | Leave docs describing removed behaviour |
| Write UTF-8 | Copy mojibake characters forward |

---

## 19. Troubleshooting

| Symptom | Cause | Fix |
| :--- | :--- | :--- |
| `Could not resolve com.railconnect.common:1.0.0-SNAPSHOT` | Shared lib not installed | `mvn -f railconnect-common/pom.xml clean install -DskipTests` |
| `Connection refused` to port 5432 | PostgreSQL container is commented out in compose | Run local PostgreSQL and `.\scripts\init-local-db.ps1`, or uncomment the `postgres` block |
| `Flyway validate failed` | Edited an applied migration, or DB ahead/behind | Never edit applied migrations; add a new one or reset the local DB |
| `Schema-validation: missing table` | `ddl-auto=validate` with unapplied Flyway | Ensure Flyway ran and the DB URL points at the right `railconnect_*` database |
| Service boots but data is empty | Seed scripts not run | `.\scripts\feed_railconnect_data.ps1` against train-catalog-service |
| `401` at a service directly | JWT is validated at the gateway | Call via `http://localhost:4000`, or supply dev headers intentionally |
| Simulation AI features return empty | Qdrant down or collection not initialized | Start `qdrant` container; `spring.ai.vectorstore.qdrant.initialize-schema=true` |
| No telemetry points | `INFLUXDB_ENABLED=false` (default in simulation-service) | Set `INFLUXDB_ENABLED=true` and start `influxdb` |
| Windows: `mvn` not found | Maven not on PATH | Use `.\mvnw.cmd -f <service>/pom.xml ...` |
| Mojibake in docs | Historic encoding damage | Write UTF-8; do not propagate the broken characters |

---

## 20. Quick reference

| Thing | Value |
| :--- | :--- |
| Gateway entry | `http://localhost:4000` |
| Actuator health | `http://localhost:<4001-4008>/actuator/health` |
| Kafka UI | `http://localhost:8080` |
| Grafana | `http://localhost:3001` |
| Prometheus | `http://localhost:9090` |
| InfluxDB | `http://localhost:8086` |
| Qdrant dashboard | `http://localhost:6333/dashboard` |
| Qdrant gRPC | `localhost:6334` |
| Kafka bootstrap | `localhost:9092` |
| Redis | `localhost:6379` |
| Elasticsearch | `localhost:9200` |


# AGENTS.md

## Working style
- Plan first: before editing, write a short plan (max 5 bullets) listing the files you expect to touch. Then execute it.
- Make the smallest change that solves the task. Don't refactor, rename, or reformat unrelated code.
- If the task is ambiguous, ask one clarifying question instead of exploring the repo to guess.

## Reading files and searching
- Don't scan the whole repo. Use targeted `grep`/`rg` to find the relevant symbol or file first.
- Read only the needed line ranges, not whole files. Never re-read a file you've already read unless it changed.
- Never read or search these: `node_modules/`, `target/`, `build/`, `dist/`, `.git/`, `*.log`, lockfiles, generated code, minified files, binaries.

## Command output
- Always limit output: pipe through `head`, `tail`, or `grep`. Never dump full logs.
- For builds and tests, run quietly and show only failures (e.g. `-q` flags, `tail -n 50`).
- Run a single relevant test or module, not the entire suite, until the final verification.

## Avoiding loops
- If the same error appears twice, stop and re-think the approach. Don't retry the same fix.
- After 3 failed attempts on one problem, stop and report what you tried, the error, and your best hypothesis.
- Don't make speculative edits "to see if it helps". Form a hypothesis from the error first.

## Limits
- Aim to finish within ~40 steps. If you're past ~60 steps, stop and summarize progress and blockers instead of continuing.
- Don't start unrelated improvements you notice along the way. List them at the end instead.

## Verification
- Run build/tests once after the change is complete, plus once per distinct failure you're fixing. Not after every small edit.

## Final response
- Keep it brief: what changed, which files, how it was verified, and anything left open.