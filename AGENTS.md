# AGENTS.md

Guidance for AI coding agents (and humans) working in the RailConnect **backend** repository.

---

## 1. Working style (read first)

- **Plan first:** before editing, write a short plan (max 5 bullets) listing the files you expect to touch. Then execute it.
- Make the smallest change that solves the task. Don't refactor, rename, or reformat unrelated code.
- If the task is ambiguous, ask one clarifying question instead of exploring the repo to guess.
- **Searching:** don't scan the whole repo. Use targeted `grep`/`rg` for the symbol or file first. Read only needed line ranges. Never re-read a file unless it changed.
- Never read or search: `node_modules/`, `target/`, `build/`, `dist/`, `.git/`, `*.log`, lockfiles, generated code, minified files, binaries.
- **Output:** always limit it (`head`, `tail`, `grep`). For builds/tests run quietly and show only failures (`-q`, `tail -n 50`). Run a single relevant test or module until final verification.
- **Loops:** if the same error appears twice, stop and re-think. After 3 failed attempts on one problem, stop and report what you tried, the error, and your best hypothesis. No speculative edits "to see if it helps".
- **Limits:** aim to finish within ~40 steps; past ~60 steps, stop and summarize progress and blockers. List unrelated improvements at the end instead of doing them.
- **Verification:** run build/tests once after the change is complete, plus once per distinct failure you are fixing. Not after every small edit.
- **Final response:** brief. What changed, which files, how it was verified, what is left open.
- **Commit message (required whenever you changed the codebase):** end every final response with a ready-to-use commit message. Do not run `git commit` or `git push` yourself; only provide the message.
  - Analyze **all** current changes, not just this task: run `git status --short` and `git diff HEAD --stat`, then read `git diff HEAD` for the files that matter (limit output as above). Include staged, unstaged, and untracked files.
  - Format (Conventional Commits): `<type>(<scope>): <summary>` where type is `feat`, `fix`, `refactor`, `test`, `docs`, `build`, `ci`, or `chore`; scope is the service or module (e.g. `booking-service`, `common`, `gateway`); summary is imperative, lowercase, no period, max ~72 chars.
  - Add a short body (bullets) explaining what changed and why, grouped by service/module. Mention new Flyway migrations, new env vars, gateway route changes, and `railconnect-common` changes explicitly.
  - If the changes span unrelated concerns, propose separate commit messages with the files each one covers, instead of one vague message.
  - If there are no changes, say so and omit the commit message.
- Use the skills, agents, rules and workflows in `.agents/` when relevant (for example `springboot-*`, `java-reviewer`, `tdd-workflow`, `code-review`).

---

## 2. What this repository is

Enterprise railway reservation, operations, and real-time transit simulation platform. **Backend only** (frontend is not in this repo): 9 independently built Spring Boot services plus 1 shared library.

| Property | Value |
| :--- | :--- |
| Runtime | Java 25 (JDK 25 required) |
| Framework | Spring Boot `4.1.0`, Spring Cloud `2025.1.2`, Spring AI (simulation + insight) |
| Build | Maven, **no parent `pom.xml`**, one build per module |
| Shared lib | `railconnect-common` `1.0.0-SNAPSHOT` (services are `0.0.1-SNAPSHOT`) |
| Config | `application.yml` (most), `application.properties` (simulation-service) |
| Data / events | PostgreSQL 16 (one DB per service, Flyway), Kafka, InfluxDB (telemetry), Qdrant (vectors), Redis |

---

## 3. Hard rules (do not break these)

1. **Never modify an applied Flyway migration.** `V1..Vn` are immutable once merged. Add `V(n+1)__description.sql`.
2. **Never commit `.env`.** Add new variables to `.env.example` with a safe placeholder and read them via `${ENV_VAR:default}`.
3. **Never remove `DeterministicSafetyValidator` from the AI dispatch path.** AI output is advisory and must be gated before execution.
4. **No parent `pom.xml`.** Each service must stay independently runnable.
5. **Build `railconnect-common` before any service.** "Cannot resolve `com.railconnect.common:1.0.0-SNAPSHOT`" almost always means a missing `install`.
6. **Don't hand-edit generated/build output:** `target/`, `.idea/`, `.git/`, `*.class`.
7. **Respect the API Gateway contract.** For a new endpoint decide explicitly if it is public or protected, and update `GatewayRoutesConfig` for new path prefixes.
8. **Keep the `ApiResponse<T>` envelope.** No bare DTOs from controllers.
9. **Write files as UTF-8.** Some docs contain mojibake; do not copy it forward.
10. **Shell is PowerShell 7+** (Windows). Commands below run from the repo root.

---

## 4. Services

Layout: `api-gateway/`, `user-service/`, `train-catalog-service/`, `booking-service/`, `payment-service/`, `notification-service/`, `feedback-service/`, `insight-service/`, `simulation-service/`, `railconnect-common/`, plus `docker/pgsql/init.sql`, `observability/`, `docs/`, `scripts/`, `.github/workflows/`, `docker-compose.yaml` (infra only), `.env.example`.
`railconnect-common` is the only module without `mvnw` and without a `Dockerfile`.

| Service | Port | Database | Gateway prefixes (under `/api/v1`) | Responsibility |
| :--- | :--- | :--- | :--- | :--- |
| api-gateway | 4000 | none | all | Routing, CORS, JWT filter, rate limiting, `/v3/api-docs/*` aggregation |
| user-service | 4001 | `railconnect_users` | `/auth/**`, `/users/**`, `/roles/**` | Registration, login, JWT, MFA (AES-GCM), RBAC |
| train-catalog-service | 4002 | `railconnect_train_catalogs` | `/trains`, `/stations`, `/availability`, `/inventory`, `/waitlist`, `/rac`, `/catalog`, `/seat-allocations` | Master data, schedules, inventory, seat allocation |
| booking-service | 4003 | `railconnect_bookings` | `/bookings/**` | PNR lifecycle, cancellation, RAC/WL |
| payment-service | 4004 | `railconnect_payments` | `/payments/**` | Razorpay/Cashfree, webhooks, refunds, idempotency, outbox |
| notification-service | 4005 | `railconnect_notifications` | `/notifications/**`, `/ws-notify` | Email/SMS/push, Kafka consumer, DLQ, STOMP |
| feedback-service | 4006 | `railconnect_feedbacks` | `/feedback/**` | Reviews, ratings, sentiment |
| insight-service | 4007 | `railconnect_insights` | `/ai/**`, `/recommendations/**` | BI, forecasting, AI chat memory, engagement |
| simulation-service | 4008 | `railconnect_simulations` | `/simulations`, `/simulation`, `/dispatch`, `/copilot`, `/analytics`, `/passenger`, `/ws/simulation` | Simulation engine, dispatch, AI copilot, telemetry |

Authoritative route prefixes: `api-gateway/src/main/java/com/railconnect/api_gateway/config/GatewayRoutesConfig.java`. Read it before adding routes. Databases are created by `docker/pgsql/init.sql` or `scripts/init-local-db.ps1`.

**Flyway state** (next number = highest + 1, never reuse): user V1-V4; train-catalog V1-V2; booking V1; payment V1-V3; notification V1; feedback V1; insight V1-V4; simulation V1-V5.

---

## 5. Shared library: `railconnect-common`

A public contract: changes affect all 9 services. Packages: `annotation` (`@RequireAuthenticated`, `@RequireAdmin`, `@RequireRoles`), `aspect` (`SecurityAuthorizationAspect`), `config` (auto-configurations), `constant` (`KafkaTopics`, `SecurityConstants`), `context` (`UserContext`, `CorrelationContext`), `dto` (`ApiResponse<T>`, `ApiError`, `PageResponse<T>`, `RealtimePushMessage`), `event` (`EventEnvelope`), `exception` (`BaseException`, `GlobalExceptionHandler`, `ResourceNotFoundException`, `ForbiddenException`, `BusinessRuleException`, `SeatUnavailableException`, `PaymentException`, `HoldExpiredException`, ...), `feign` interceptors, `filter` (`CorrelationIdFilter`, `RequestLoggingFilter`, `UserContextFilter`).

- **Envelope:** `ApiResponse.success(data, "message", correlationId)` / `ApiResponse.error("CODE", "message", correlationId)`. Fields: `success`, `message`, `data`, `error{code,message}`, `timestamp`, `correlationId`. No second response shape.
- **Headers:** `X-Correlation-Id`, `X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-Mfa-Verified`, `X-Device-Id`.
- **Roles:** `ROLE_USER`, `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_DISPATCHER`, `ROLE_STATION_MASTER`, `ROLE_SUPPORT`, `ROLE_ANALYST`, `ROLE_SYSTEM`.
- **Kafka topics:** `auth.events`, `user.events`, `booking.events`, `payment.events`, `inventory.events`, `notification.events`, `review.events`, `feedback.events`, `insight.events`, `payment.webhook.events`; DLQs `notification.dlq`, `booking.dlq`, `payment.dlq`; simulation `simulation.train.state`, `simulation.delay.event`, `simulation.dispatch.decision`, `simulation.clock.tick`. Always use the constants (`KafkaTopics`, simulation `TopicConstants`), never inline strings.

---

## 6. Infrastructure and local startup

**`docker-compose.yaml` does NOT start PostgreSQL or the services.** Active: `redis`, `kafka`, `elasticsearch`, `influxdb`, `qdrant`, `prometheus`, `grafana`, `kafka-ui`. Commented out (intentionally, do not delete): `postgres`, `alertmanager`, `loki`, `promtail`, all 9 services. So `docker compose up -d postgres` does nothing. Run PostgreSQL locally and `.\scripts\init-local-db.ps1`, or uncomment the `postgres` block.

```powershell
Copy-Item .env.example .env                      # once; fill real values
docker compose up -d                             # infra only
.\scripts\init-local-db.ps1                      # create the 8 databases
mvn -f railconnect-common/pom.xml clean install -DskipTests   # FIRST
# then, in order: user, train-catalog, booking, payment, notification, feedback, insight, simulation, api-gateway
mvn -f <service>/pom.xml spring-boot:run
```

Seed data (after train-catalog is up on 4002): `.\scripts\feed_railconnect_data.ps1 -CatalogBaseUrl "http://localhost:4002"`, or `python scripts/feed_railconnect_data.py`, or `.\scripts\seed_simulation_data.ps1 -Database "railconnect_simulations"`.

---

## 7. Configuration

- Services load `.env` via `spring.config.import=optional:file:../.env[.properties],optional:file:.env[.properties]`, so a service started from its own directory reads the repo-root `.env`.
- Every value must resolve without `.env` using `${ENV:default}` chains, e.g. `${PAYMENT_SERVICE_DB_URL:${DB_URL:jdbc:postgresql://localhost:5432/railconnect_payments}}`, `${PAYMENT_SERVICE_PORT:${SERVER_PORT:4004}}`.
- New env vars go in `.env.example` **and** the service config with a default. Patterns: `<SERVICE>_SERVICE_DB_URL`, `<SERVICE>_SERVICE_PORT`.
- Never hardcode credentials, API keys, webhook secrets. `spring.jpa.hibernate.ddl-auto=validate` everywhere; schema comes from Flyway only.

---

## 8. Build and test commands

No parent POM; always target a module (`.\mvnw.cmd` exists in services if `mvn` is not on PATH).

```powershell
mvn -f railconnect-common/pom.xml clean install -DskipTests    # first, and after any common change
mvn -f simulation-service/pom.xml clean package                # one service
mvn -f simulation-service/pom.xml test                         # its tests
mvn -f simulation-service/pom.xml test -Dtest=SimulationEngineIntegrationTest#shouldAdvanceClock
# all modules (skip non-module dirs)
Get-ChildItem -Directory -Exclude ".idea","docker","observability","docs","scripts",".github" |
  ForEach-Object { mvn -f "$($_.FullName)/pom.xml" clean install -DskipTests }
```

---

## 9. Conventions

**Layered services** (user, train-catalog, booking, payment, notification, feedback, insight): `com.railconnect.<service>` with `controller/` (REST only), `service/` (logic, transactions), `repository/`, `entity/`, `dto/`, `event/`, `config/`. Feature modules: `auth/` (user), `allocation/` (train-catalog), `engagement/` and `ai/` (insight).

**simulation-service is domain-oriented on purpose** (`domain/`, `simulation/`, `scheduling/`, `dispatch/`, `ai/`, `analytics/`, `passenger/`, `events/`, `telemetry/`, `websocket/`, `client/`, `infrastructure/` under `com.railconnect.simulation_service`). Match the module you edit; do not restructure it into controller/service/repository.

**Java/Spring rules**
- Constructor injection only; no `@Autowired` fields. `record` for immutable DTOs; Lombok classes for entities.
- Bean validation on request DTOs (`@Valid`, `@NotBlank`, `@Email`, `@Min`, ...).
- Throw domain exceptions (common or service-local); let `GlobalExceptionHandler` map them. No inline error responses.
- SLF4J placeholders only; never log secrets, tokens, full PAN, MFA keys, or full auth/payment/MFA request bodies. No `System.out.println`.
- Thin controllers: validate, delegate, wrap in `ApiResponse`. Transactions in the service layer.
- Use `Instant`/UTC; no `LocalDateTime.now()` without a clock abstraction. Sequences and constraints live in Flyway, not code.

**API**
- Base path `/api/v1/...`; `PageResponse<T>` for paged data. Status codes: 201 create, 200 read/update, 204 delete, 400 validation, 401 unauthenticated, 403 forbidden, 404 missing, 409 conflict/business rule, 422 unprocessable, 429 rate limited, 500 unexpected.
- Add OpenAPI annotations (`@Operation`, `@Tag`, `@Parameter`) on new endpoints.
- WebSockets: `/ws-notify`, `/ws/simulation`. The gateway strips `Origin` on those routes; do not re-add CORS in downstream WebSocket handlers.

**Security**
- JWT is validated at the gateway; services trust injected `X-User-*` headers. Authorize with `@RequireAuthenticated` / `@RequireAdmin` / `@RequireRoles`. Read the caller via `UserContext`; don't re-parse tokens.
- Payment webhooks must verify provider signatures and be idempotent. Rate limiting and CORS live only in the gateway.

---

## 10. Testing

- JUnit 5, Mockito, AssertJ, Spring Boot Test, H2 for DB tests, jqwik (train-catalog property tests), Testcontainers `1.21.4` available.
- Integration: `@SpringBootTest` + `@ActiveProfiles("test")` with the module's `application-test.yml` (simulation uses `application-test.properties`). api-gateway has no test profile file; don't add a profile without its resource file.
- Unit tests: `@ExtendWith(MockitoExtension.class)`, no Spring context.
- No test may depend on live Kafka, InfluxDB, or Qdrant; mock or stub.
- After changing `railconnect-common`, run tests for affected services, not just the library.

---

## 11. Simulation service (operational core)

Read `docs/simulation/AI_COPILOT_AND_RAG.md` and `docs/architecture/SIMULATION_ARCHITECTURE.md` before large changes.

Key classes: `TrainLifecycleState` (17 states) + `TrainRuntimeManager`; `RailwayNetworkGraph` (Dijkstra); `TrainGenerationService` (modes `ON`/`OFF`/`DRY_RUN`); `ConflictValidator`/`ConflictResolver` (strategies `ChangePlatform`, `ShiftDeparture`, `ChangeHaltDuration`); `DefaultSimulationClock` (1.0x-60.0x); `PositionEngine`/`SpeedProfile` (15% accel, 70% cruise, 15% decel); `PlatformManager`/`TrackManager`; `DelayEngine`; `Dispatcher`, `PriorityEngine`, `HeadwayValidator`, `JunctionArbiter`, sealed `Command` + `CommandBus`; `AIDispatchAdvisor`, `DispatchRAGService`, `DecisionRouter`, `DeterministicSafetyValidator`; OTP/energy/post-mortem analytics; `KafkaSimulationEventPublisher`; `InfluxTelemetryService` (`INFLUXDB_ENABLED`); `SimulationWebSocketPublisher`.

Non-negotiables:
- **AI never bypasses determinism.** `AIDispatchAdvisor` output is a recommendation: validate with `DeterministicSafetyValidator` (blocks priority inversions) and route via `DecisionRouter` before any command runs.
- **Dispatch commands are the only mutation path** for priority, platform, hold, release, delay injection, conflict resolution. Never mutate runtime state from controllers.
- **Optimistic locking is enforced** on dispatch commands. Handle retries explicitly; never swallow `OptimisticLockException`.
- **Delay propagation is directional and cascading** (parent to children). Don't flatten it into one global delay.
- **Telemetry is best-effort:** InfluxDB failure must never fail a dispatch decision; Qdrant down must degrade AI features, not the deterministic engine.
- `SimulationDataInitializer` warms Qdrant on boot and must stay idempotent.

---

## 12. CI/CD

`.github/workflows/ci.yml`: `detect-changes` (path-filtered fan-out; any change under `railconnect-common/**` builds every service) calls `reusable-build-service.yml` per service: installs common, `mvn clean package`, Docker build, **non-blocking** Trivy scan, push to Docker Hub on `main` and `v*.*.*` tags.

Known gaps: **simulation-service has no CI build job** (verify locally before merging); no separate test job or coverage gate.

---

## 13. Task recipes

- **New endpoint:** DTO with validation, controller returning `ApiResponse<T>`, service with `@Transactional` on writes, reuse a common exception, unit test (Mockito) plus integration test if persisted, add route in `GatewayRoutesConfig` if a new prefix, update `docs/api/API_INTEGRATION_GUIDE.md` if client-facing.
- **New column:** add `V<n+1>__<description>.sql` in the service's `src/main/resources/db/migration/`, update entity/DTO/mapper, add a test against H2. Never edit `V1..Vn`.
- **New Kafka event:** add/reuse a topic constant; cross-service payloads go in common `event/`; wrap in `EventEnvelope`; keep `spring.json.add.type.headers=false` with `ErrorHandlingDeserializer`; publish after commit where correctness matters (outbox in payment-service); provide a DLQ path.
- **Change `railconnect-common`:** keep backward compatible, `install` it, rebuild and test every consumer, call it out in the PR (affects all 9 services).
- **New role:** constant in `SecurityConstants`, update `docs/security/RBAC_SPECIFICATION.md`, Flyway migration if role metadata is stored (see user-service `V4`), update gateway authorization if path access differs.

---

## 14. Troubleshooting

| Symptom | Fix |
| :--- | :--- |
| `Could not resolve com.railconnect.common:1.0.0-SNAPSHOT` | `mvn -f railconnect-common/pom.xml clean install -DskipTests` |
| Connection refused on 5432 | Postgres is commented out in compose: run local PostgreSQL + `init-local-db.ps1`, or uncomment the block |
| `Flyway validate failed` | Applied migration was edited or DB out of sync: add a new migration or reset the local DB |
| `Schema-validation: missing table` | Flyway did not run, or the URL points at the wrong `railconnect_*` DB |
| Empty data | Run the seed scripts against train-catalog-service |
| `401` calling a service directly | JWT is checked at the gateway: call `http://localhost:4000` |
| Simulation AI returns empty | Start `qdrant`; ensure `spring.ai.vectorstore.qdrant.initialize-schema=true` |
| No telemetry points | Set `INFLUXDB_ENABLED=true` and start `influxdb` |

---

## 15. Docs and quick reference

Docs: `docs/architecture/SYSTEM_ARCHITECTURE.md`, `docs/architecture/SIMULATION_ARCHITECTURE.md`, `docs/simulation/AI_COPILOT_AND_RAG.md`, `docs/simulation/SIMULATION_USER_GUIDE.md`, `docs/security/AUTHENTICATION_AND_MFA.md`, `docs/security/RBAC_SPECIFICATION.md`, `docs/api/API_INTEGRATION_GUIDE.md`, `docs/operations/OBSERVABILITY_AND_MONITORING.md`, `docs/operations/DATA_INITIALIZATION_RUNBOOK.md`, `docs/RUNBOOK_DATA_INITIALIZATION.md` (its `docker compose up -d postgres` step is stale, see section 6), `docs/RAILCONNECT_SIMULATION_MASTER_SPEC.md`, `docs/notion_specs/` (ADRs), `docs/data/` (seed datasets). Update the relevant doc when behaviour changes.

Observability: every service exposes `health,info,metrics,prometheus` via Actuator; logs carry the correlation id (respect `RequestLoggingFilter`).

| Thing | Value |
| :--- | :--- |
| Gateway | `http://localhost:4000` |
| Service health | `http://localhost:<4001-4008>/actuator/health` |
| Kafka UI / bootstrap | `:8080` / `localhost:9092` |
| Grafana / Prometheus | `:3001` / `:9090` |
| InfluxDB / Redis / Elasticsearch | `:8086` / `:6379` / `:9200` |
| Qdrant dashboard / gRPC | `:6333/dashboard` / `:6334` |