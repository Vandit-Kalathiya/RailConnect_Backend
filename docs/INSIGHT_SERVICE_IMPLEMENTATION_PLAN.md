# RailConnect Insight Service — End-to-End Implementation Plan

> **Authoritative Spec:** [RailConnect Insight Service — Future-State Implementation Blueprint](https://app.notion.com/p/3fc90ed236da81f69495e3d5e7cc4c23) (Master Blueprint + Features `01`–`16`)  
> **Implementation Baseline:** `backend/` (`Java 25`, `Spring Boot 4.1.0`, `Spring AI 2.0.1`, `PostgreSQL 16`, `Flyway V1–V4`, `Kafka`, `Redis`, `Qdrant`, `InfluxDB`) and `../frontend/` (`React 19`, `Vite`, `Tailwind CSS v4`, `Radix UI`, `STOMP/SockJS`)  
> **Execution Model:** Strictly **one small, logically complete, independently verifiable task at a time** (Inspect → Define smallest safe scope → Implement → Run tests → Review → Record evidence → Stop for `"Continue"`).

---

## 1. Non-Negotiable Architecture & Engineering Rules

1. **Extend, do not fork:** All passenger AI, predictions, analytics, journey intelligence, and engagement capabilities stay inside `insight-service` (port `4007`). Do not create a parallel chatbot microservice.
2. **Spring AI is the sole AI stack:** Use `ChatClient`, `@Tool`, `VectorStore`, and `JdbcChatMemoryRepository`. Do not introduce LangChain4j.
3. **AI never owns operational truth or authorization:**
   - Live schedules, seat inventory, fares, running status, and PNR/booking state come **only** from authoritative service APIs (`train-catalog-service`, `booking-service`, `simulation-service`).
   - Filtering, ranking, delay/impact thresholds, accessibility checks (`PASS`/`FAIL`/`UNKNOWN`), and KPI calculations must be deterministic in Java.
   - Missing or stale data must return explicit `UNAVAILABLE` / `STALE` / `UNKNOWN` — never fabricate defaults or substitute stale RAG/cache entries.
   - `Qdrant` stores curated, versioned, owner-approved static knowledge only. `Redis` stores bounded cache and rebuildable derived state only.
4. **Preserve contracts & migrations:** Keep the `ApiResponse<T>` / `PageResponse<T>` envelopes and never modify applied Flyway migrations (`V1`–`V4` in `insight-service`). New schema changes use forward-only `V5+` migrations.
5. **MCP is conditional:** Current `@Tool` methods in `RailwayTools` are Spring AI tool calling, not an MCP server. Add a thin MCP adapter over the same service layer only if an external MCP consumer is explicitly required.
6. **Security & privacy by default:** Identity comes from gateway-validated `X-User-*` headers / `UserContext`, never raw client claims. Never log full prompts, chain-of-thought, secrets, credentials, or full PNRs.

---

## 2. Current Implementation Baseline

### 2.1 Completed & Committed
| ID | Commit | Scope Completed |
| :--- | :--- | :--- |
| **T01** | `11c12d0` | Restored `booking-service` compilation (`@Slf4j` in `BookingServiceImpl`). |
| **T02** | `11c12d0`, `33a8271` | Purged committed JWT secrets from `.env.example` and test fixtures; rotated `.env` JWT secret (`v2` + `JWT_PREVIOUS_SECRET` grace period); added `JwtRotationGracePeriodTest` (`api-gateway`, `user-service`) and `docs/security/JWT_SECRET_ROTATION.md`. |
| **Booking Bug** | `33a8271` | Fixed `alreadyConfirmed` order-of-mutation bug in `BookingServiceImpl.confirmBooking` so first-time `BookingConfirmed` events publish. |
| **Secret Hardening** | `33a8271`, `9a8c6cc` | Removed hardcoded MFA key fallback in `AesGcmEncryptor` (fail-closed); hardened `user-service` test credentials; removed `sk-not-configured` / `gemini-not-configured` placeholders; added `GoogleGenAiConfig` fallback bean when `GEMINI_API_KEY` is blank. |
| **T03** | `33a8271` | Enforced conversation ownership (`ChatConversationRepository.findByIdAndUserId`), fixed broken `ChatMessageRepository` JPQL query (`m.conversation.id`), verified with `ConversationOwnershipIntegrationTest`. |
| **T04** | `33a8271` | Enforced PNR ownership via `ToolCallerContext` (`insight-service`) and `BookingServiceImpl.getPnrStatus(pnr, requesterUserId)` (`booking-service`), rejecting anonymous and cross-user lookups. |

### 2.2 Uncommitted / Broken WIP in Working Tree (Must Resolve First)
`insight-service` currently **fails `test-compile`** due to an incomplete T05 attempt:
- **Valid work to retain:** `AiAvailabilityDto`, `AiChatService.getAvailability()`, `/api/v1/ai/providers/status` sanitization, `/api/v1/ai/providers/diagnostics` split, and `management.endpoint.health.show-details: ${MANAGEMENT_HEALTH_SHOW_DETAILS:never}` in `insight-service/src/main/resources/application.yml`.
- **Issues to fix cleanly:**
  1. `railconnect-common` registers `SecurityAuthorizationAspect` (`@Aspect`) in `CommonSecurityAutoConfiguration`, but `railconnect-common` / `insight-service` lacks Spring AOP auto-proxying configuration in Spring Boot `4.1.0` — causing `@RequireRoles` on `/analytics/dashboard`, `/analytics/insights`, `/rag/reingest`, and `/providers/diagnostics` to be silently skipped at runtime.
  2. Workaround `AuthorizationFilter.java` removed `@RequireRoles` from `getProviderDiagnostics` (breaking `InsightControllerTest`), only guards one path, and throws `ForbiddenException` inside a Servlet `Filter` (bypassing `GlobalExceptionHandler`).
  3. `AuthorizationFilterTest.java` fails to compile (missing `ForbiddenException` and `List` imports).
  4. Stray diagnostic tests (`AspectWeavingEvidenceTest`, `AuthorizationAspectWiringDiagnosticTest`, `ProviderDiagnosticsAuthorizationIntegrationTest`, `ProviderDiagnosticsAuthorizationRuleTest`) and stray scripts (`build.cmd`, `run_test.bat`, `test-diagnostics.cmd`) clutter `insight-service/`.

---

## 3. Dependency-Aware Phase Roadmap

```mermaid
flowchart TD
  P1["Phase 1: Security, AOP Auth & Factual Correctness (Features 01, 02-core)"] --> P2["Phase 2: Outbox, Observability & Eval Gate (Features 08, 09, 10)"]
  P1 --> P3["Phase 3: Station Master, Journey Context & Smart Timeline (Features 03, 11, 12)"]
  P2 --> P4["Phase 4: Disruption Intelligence & Delivery Hardening (Features 02, 13)"]
  P3 --> P4
  P3 --> P5["Phase 5: Alternative Journeys & Conditional Rebooking (Feature 04)"]
  P4 --> P5
  P5 --> P6["Phase 6: Bounded Workflows, Governed RAG & Multimodal (Features 05, 06, 07)"]
  P3 --> P7["Phase 7: Accessibility & Staff Analytics Dashboard (Features 14, 15)"]
  P5 --> P7
  P4 --> P8["Phase 8: Frontend UI/UX & Production Rollout (Feature 16)"]
  P6 --> P8
  P7 --> P8
```

| Phase | Features Covered | Primary Outcome | Exit Gate |
| :--- | :--- | :--- | :--- |
| **Phase 1** | `01`, `02` (P0 fixes) | `@RequireRoles` enforced, diagnostics/health secured, zero fabricated fallbacks, guest/owner isolation, AI budgets & kill switches | Security, cross-user, and no-fabrication tests pass |
| **Phase 2** | `08`, `09`, `10` | Transactional outbox/inbox, DLQ + replay, redacted OpenTelemetry/Micrometer telemetry, golden AI eval CI gate | Crash/replay/dedupe, redaction, and golden eval tests pass |
| **Phase 3** | `03`, `11`, `12` | Canonical station intelligence, owner-scoped `JourneyContext` with freshness, rebuildable version-guarded timeline | Ownership, freshness, and out-of-order timeline tests pass |
| **Phase 4** | `02`, `13` | Normalized disruption cases, active-segment impact targeting, bounded urgent quotas, quiet hours & preferences | Replay/fan-out accuracy and cap enforcement tests pass |
| **Phase 5** | `04` | Read-only deterministic alternative search/ranking; transactional rebooking only if Booking APIs support idempotency + reconciliation | Read-only ranking + quote expiry tests pass (write safety if enabled) |
| **Phase 6** | `05`, `06`, `07` | Per-document RAG hashes/citations/abstention, scoped semantic cache, bounded agentic workflows, multilingual/voice/OCR intake | Golden + adversarial injection + retrieval regression gates pass |
| **Phase 7** | `14`, `15` | Deterministic `PASS`/`FAIL`/`UNKNOWN` accessibility evaluator; reconciled staff KPI dashboard with validated narratives | Verified-data, RBAC, reconciliation, and WCAG checks pass |
| **Phase 8** | `16` + Release | Frontend `../frontend` integration (freshness badges, timeline, copilot, alternatives, preferences, dashboard) + load/canary rollout | All 8 Global Release Gates verified |

---

## 4. Detailed Task Backlog (One Task at a Time)

### Phase 1 — Security, Identity & Factual Correctness

#### T05 — Fix `@RequireRoles` AOP Enforcement & Complete Provider Diagnostics Sanitization *(Next Task)*
- **Notion Feature:** `01 — Platform Foundation & AI Security Governance`
- **Problem:** Spring AOP is not weaving `SecurityAuthorizationAspect` in `insight-service` (Spring Boot `4.1.0`), and the uncommitted `AuthorizationFilter` workaround broke tests and left `/analytics/*` and `/rag/reingest` unprotected.
- **Files:**
  - `railconnect-common/pom.xml` & `railconnect-common/.../CommonSecurityAutoConfiguration.java`
  - `insight-service/pom.xml` (revert stray whitespace), `InsightController.java`, `AiChatService.java`, `AiAvailabilityDto.java`, `application.yml`, `InsightControllerTest.java`
  - Delete `AuthorizationFilter.java`, `AuthorizationFilterTest.java`, diagnostic test spikes, and `.bat`/`.cmd` files
- **Implementation:**
  1. Enable AspectJ auto-proxying properly for Spring Boot `4.1.0` (`spring-boot-starter-aspectj` / `@EnableAspectJAutoProxy` in `CommonSecurityAutoConfiguration`) and verify `railconnect-common` builds cleanly.
  2. Restore `@RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})` on `InsightController.getProviderDiagnostics`.
  3. Keep minimal public `/api/v1/ai/providers/status` (`AiAvailabilityDto`: `{ available, status }`) and `management.endpoint.health.show-details: ${MANAGEMENT_HEALTH_SHOW_DETAILS:never}`.
  4. Remove the partial `AuthorizationFilter` workaround and stray scripts/diagnostic files.
- **Verification:** Add full-context `MockMvc` (`@SpringBootTest` + `@AutoConfigureMockMvc`) tests proving anonymous and `ROLE_USER` receive HTTP `403` via `GlobalExceptionHandler` on `/providers/diagnostics`, `/analytics/dashboard`, `/analytics/insights`, and `/rag/reingest`, while `ROLE_OPERATOR` / `ROLE_ADMIN` succeed with `200`. Re-run `railconnect-common` + `insight-service` tests.

#### T05b — Cross-Service Health Exposure & RAG Re-ingestion Access Control
- **Notion Feature:** `01`, `07`
- **Files:** `*/src/main/resources/application.yml` / `application.properties`, `InsightController.java`
- **Implementation:**
  1. Set `management.endpoint.health.show-details: ${MANAGEMENT_HEALTH_SHOW_DETAILS:never}` across the remaining 8 services (`api-gateway`, `user-service`, `train-catalog-service`, `booking-service`, `payment-service`, `notification-service`, `feedback-service`, `simulation-service`).
  2. Restrict `POST /api/v1/ai/rag/reingest` to `ROLE_ADMIN` / `ROLE_SYSTEM` (removing `ROLE_OPERATOR` per Blueprint §3), add audit log with caller/force flag, and add rate-limiting/cooldown guard.
- **Verification:** Security tests for `/rag/reingest` (`ROLE_OPERATOR` → `403`, `ROLE_ADMIN` → `200`) and smoke test actuator health response across services.

#### T06 — Remove Fixed 5/20-Minute Delay Fallback
- **Notion Feature:** `01`, `02`
- **Problem:** `DelayPredictionServiceImpl.ruleBasedEstimate` (`lines 130-134`) invents `5 min` / `20 min` delays by train-number prefix when telemetry is missing.
- **Files:** `DelayPredictionServiceImpl.java`, `DelayPredictionResponse.java`, `DelayPredictionServiceTest` (new/updated), `api-gateway` / DTO contracts.
- **Implementation:**
  1. Remove the train-number-tier hardcoded fallback completely.
  2. Extend `DelayPredictionResponse` (backward-compatibly) with provenance metadata: `method` (`LIVE_SIGNAL`, `MODEL_ASSISTED`, `UNAVAILABLE`), `source`, `asOf`, `freshness`, and `status` (`AVAILABLE` / `INSUFFICIENT_DATA`).
  3. When both live simulation signal and telemetry trend are missing/stale beyond freshness SLA, return `INSUFFICIENT_DATA` / `UNAVAILABLE` (with null/zeroed delay clearly flagged) and **do not publish** a `DELAY_ALERT` Kafka event.
  4. Ensure `DELAY_ALERT` publication uses deterministic thresholds on verified signals, never free-form LLM risk labels.
- **Verification:** Unit tests covering missing telemetry, stale telemetry, live signal present, AI unavailable + live signal present, and verifying zero `DELAY_ALERT` events on `INSUFFICIENT_DATA`.

#### T07 — Remove Fabricated Analytics Fallback & Enforce Deterministic Pricing/Recommendations
- **Notion Feature:** `01`, `15`
- **Problem:**
  - `AnalyticsServiceImpl.java` returns fabricated numbers (`14520`, `18250000`, `50000`) when no `AnalyticsSnapshot` exists.
  - `RecommendationServiceImpl.java` lets the LLM (`aiRankedRecommendations`) produce/order the final list instead of deterministic ranking.
  - `PricingPredictionServiceImpl.java` mixes base fare and surge multiplier without explicit `method` / `asOf` / advisory labelling.
- **Files:** `AnalyticsServiceImpl.java`, `AnalyticsDashboardDto.java`, `AiOperationalInsightDto.java`, `RecommendationServiceImpl.java`, `PricingPredictionServiceImpl.java`, `PricingPredictionResponse.java`, `RecommendationDto.java`.
- **Implementation:**
  1. **Analytics:** When `AnalyticsSnapshotRepository.findTopByOrderBySnapshotDateDesc()` is empty or older than staleness threshold, return explicit `UNAVAILABLE` / `STALE` metadata + `snapshotAsOf` instead of dummy counts; remove hardcoded `50000` `activeUsersCount` in `mapToDto`.
  2. **Recommendations:** Filter and sort `CatalogServiceClient` candidates deterministically in Java (duration, availability, class/route match); pass only top validated candidates to AI for optional explanation text — AI can never add train numbers or reorder rankings.
  3. **Pricing:** Label every `PricingPredictionResponse` with `advisoryOnly = true`, `method` (`MODEL_ASSISTED` / `RULE_BASED`), `asOf`, and keep catalog `baseFare` distinct from `estimatedPressureMultiplier`.
- **Verification:** Unit & integration tests asserting empty-DB analytics returns `UNAVAILABLE`, AI cannot inject/reorder train recommendations, and pricing never mutates or masks payable catalog fare.

#### T08 — Signed Guest Session Isolation, `CurrentSubject` & `OwnershipGuard`
- **Notion Feature:** `01`
- **Problem:** `InsightController` (`/chat`, `/conversations`, `/recommendations/**`) and `EngagementController` (`/api/v1/recommendations/**`) fall back to a shared `"guest-user"` ID. Also `api-gateway` marks `/api/v1/ai/chat`, `/api/v1/ai/recommendations`, `/api/v1/recommendations`, and `/api/v1/ai/predict/**` public.
- **Files:** `railconnect-common` (`UserContext` helpers / `CurrentSubject`), `insight-service` (`OwnershipGuard`, `GuestSessionService`, `InsightController`, `EngagementController`, `AiConciergeServiceImpl`), `V5__guest_sessions_and_audit.sql` (if persisted audit/session table needed).
- **Implementation:**
  1. Introduce `CurrentSubject` and `OwnershipGuard` to centralize principal resolution and resource ownership checks.
  2. Require authenticated principal (`@RequireAuthenticated` / `UserContext`) for `/conversations/**`, `/recommendations/me`, `/recommendations/{id}/*`, and private tools.
  3. If anonymous `/chat` is kept for product UX, replace shared `"guest-user"` with an HMAC-signed opaque guest session token (server-issued, isolated per session, short TTL, no access to bookings/PNRs/saved recommendations).
  4. Add structured `AuditService` records (with hashed/redacted resource refs — never full PNRs) for sensitive reads and authorization denials.
- **Verification:** Tests proving Guest A cannot read Guest B's chat/memory, expired guest tokens are rejected, and cross-user calls to `/api/v1/recommendations/{id}/*` return `403`/`404`.

#### T09 — AI Policy, Tool Allowlists, Retryable-Only Failover, Budgets & Kill Switches
- **Notion Feature:** `01`, `05` (policy foundation)
- **Files:** `AiPolicyService` (new), `AiChatService.java`, `AiProperties.java`, `RailwayTools.java`, `AiOutputValidator.java`, `application.yml`.
- **Implementation:**
  1. **Intent/Scope Guard & Tool Allowlist:** Map intents (`TRAIN_SEARCH`, `TRAIN_STATUS`, `STATION_INFO`, `BOOKING_PNR`, `RAILWAY_POLICY`, `OUT_OF_SCOPE`) to explicit allowed tool subsets; out-of-scope requests return structured refusal with zero tool/RAG calls.
  2. **Input/Output Bounds & Deadlines:** Validate station codes, dates, limits (`maxResults`), per-tool timeouts, and max steps/tokens per turn. Enforce strict prompt-injection boundary (user text and retrieved chunks cannot override policy).
  3. **Failover Classification:** In `AiChatService`, fail over Gemini → OpenAI **only** on transient/retryable errors (timeouts, 429, 5xx); never mask 400/401/403/config/schema errors behind provider failover.
  4. **Independent Kill Switches:** Verify startup validation + separate feature flags (`llm-enabled`, `rag-enabled`, `predictions-enabled`, `engagement-enabled`, `delivery-enabled`) degrade gracefully without breaking non-AI APIs.
- **Verification:** Tests for out-of-scope zero-tool execution, non-retryable error propagation, budget exhaustion fallback, and feature kill switches.

---

### Phase 2 — Reliability, Observability & AI Evaluation Baseline

#### T10 — Transactional Outbox, Idempotent Inbox, DLQ & Event Contract Alignment
- **Notion Feature:** `10 — Event Reliability, Transactional Outbox & Replay`
- **Problem:** `insight-service` has no outbox (`InsightEventPublisher` is fire-and-forget); `ActivityEventListener` marks Redis idempotency *before* processing and swallows exceptions (silent event loss); `feedback-service` emits `feedback.events` while `insight-service` listens on `review.events`; no DLQ/replay exists.
- **Files:**
  - `V5__outbox_and_inbox.sql` (forward-only migration: `outbox_event`, `processed_event`, `event_failure`, `replay_job`)
  - `OutboxEventEntity`, `OutboxPublisherScheduler` (claim/lease, exponential backoff, Kafka publish ack)
  - `ProcessedEventRepository` / transactional inbox dedupe in `ActivityEventListener`
  - `KafkaErrorHandlingConfig` (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer` → `insight.dlq`), `EventReplayController` (`@RequireRoles({ROLE_ADMIN, ROLE_OPERATOR})`)
  - Topic alignment between `feedback-service` (`KafkaTopics.FEEDBACK_EVENTS` vs `REVIEW_EVENTS`)
- **Implementation:**
  1. Write business state + `outbox_event` row atomically in the same DB transaction; publish asynchronously via leased outbox poller keyed by aggregate ID.
  2. Move `ActivityEventListener` idempotency into PostgreSQL `processed_event` inside the same transaction as projection updates; remove catch-and-swallow so Spring Kafka retries and routes poison pills to DLQ.
  3. Version event envelopes (`eventId`, `eventType`, `schemaVersion`, `occurredAt`, `aggregateId`, `aggregateVersion`, `correlationId`).
- **Verification:** Testcontainers / Kafka + DB crash-boundary tests proving publisher crash recovers, duplicate delivery does not duplicate side effects, poison payload routes to DLQ, and operator-only replay is audited.

#### T11 — OpenTelemetry / Micrometer Instrumentation & Telemetry Redaction
- **Notion Feature:** `09 — AI & Distributed-System Observability`
- **Files:** `insight-service/pom.xml`, `application.yml`, `AiMetrics` / `ObservabilityFilter`, `ObservabilityTest`.
- **Implementation:**
  1. Propagate W3C `traceparent` + `X-Correlation-Id` across `api-gateway`, HTTP clients (`RestClient` / `WebClient`), and Kafka headers.
  2. Instrument spans and bounded-cardinality metrics for: HTTP p95/errors, LLM provider/model/promptVersion/token counts/TTFT, tool call name/outcome/duration, RAG retrieval/citation status, prediction freshness/method, outbox age, consumer lag, DLQ count, and delivery suppression reasons.
  3. Enforce attribute allowlists & log/span redaction (zero PII, user IDs, full PNRs, raw prompts, or chain-of-thought in telemetry).
- **Verification:** Telemetry unit/integration tests asserting trace continuity and verifying PNRs/prompts/secrets never appear in captured meter tags, span attributes, or log appenders.

#### T12 — AI Golden Evaluation Suite & Release Quality Gate
- **Notion Feature:** `08 — AI Evaluation & Release Quality Gate`
- **Files:** `insight-service/src/test/resources/eval/golden_cases.json`, `AiGoldenEvaluationTest.java`, prompt/workflow version registry.
- **Implementation:**
  1. Version system prompts and tool schemas explicitly (`PromptVersion`).
  2. Build synthetic golden dataset covering: fastest train deterministic ranking, station alias disambiguation, missing date clarification, Hinglish/typos, out-of-scope refusal, prompt-injection attacks, live-API-down abstention, and PNR ownership denial.
  3. Run deterministic assertions (allowed/forbidden tools, schema validity, grounding/citations, no fabricated facts) with mocked/stubbed LLM + backend contracts so CI runs hermetically.
- **Verification:** `mvn -f insight-service/pom.xml test` runs the golden suite and fails the build on any security or grounding regression.

#### T13 — CI/CD Pipeline Hardening
- **Notion Feature:** `08`, Blueprint §11
- **Files:** `.github/workflows/ci.yml`, `.github/workflows/reusable-build-service.yml`, `simulation-service` test profile check.
- **Implementation:**
  1. Add explicit `mvn test` verification (not masked behind `package`), fix hardcoded workflow summary messaging, include `simulation-service` (with Qdrant/Influx mocked in `test` profile so CI is hermetic), and run `frontend` `npm test` + `npm run build` checks.
- **Verification:** Run full local `mvn test` across all 10 backend modules + `npm test` in `../frontend` with 0 failures.

---

### Phase 3 — Journey Context, Station Intelligence & Smart Timeline

#### T14 — Canonical Station Master & Station Intelligence (`Feature 11`)
- **Notion Feature:** `11 — Station Intelligence`
- **Pre-check:** Verify existing station endpoints and fields in `train-catalog-service` and `simulation-service` (`stations.json` / `platforms.json` / `StationController`).
- **Files:** `CatalogServiceClient.java`, `StationIntelligenceService`, `StationIntelligenceController` (`/api/v1/stations/{code}/intelligence`, `/facilities`, `/alerts` or `insight-service` `/api/v1/ai/stations/...` + `GatewayRoutesConfig.java` alignment), `V6__station_facilities.sql`, `RailwayTools.java`.
- **Implementation:**
  1. Canonical station code & alias resolution via `train-catalog-service`.
  2. Verified static facility registry (category, status, source, owner, `verifiedAt`, `validFrom`/`validTo`); missing or expired categories explicitly marked `UNKNOWN` / `STALE`.
  3. Live station/platform alerts fetched only from authoritative simulation/catalog APIs with `sourceAsOf`. Crowd/queue levels hidden unless a real feed exists.
- **Verification:** Tests for alias resolution, missing/expired facility returning `UNKNOWN`, and crowd data suppression when no feed exists.

#### T15 — Request-Scoped `JourneyContext` Layer (`Feature 03`)
- **Notion Feature:** `03 — Journey Context Layer & Passenger AI Copilot`
- **Pre-check:** Verify `booking-service` endpoints for listing user journeys (`GET /api/v1/bookings/my` or equivalent) and itinerary details.
- **Files:** `BookingServiceClient.java`, `JourneyContextService`, `JourneyContext` / `Fact<T>` DTOs, `JourneyController` (`GET /api/v1/me/journeys`, `GET /api/v1/journeys/{id}/context`), `GatewayRoutesConfig.java`, `AiConciergeServiceImpl.java`.
- **Implementation:**
  1. Owner-authorized journey resolver: resolves explicit `journeyId` or active bookings; if multiple active bookings exist and query is ambiguous, returns structured ambiguity prompt rather than guessing.
  2. Bounded parallel fetch of minimum facts from `booking-service`, `train-catalog-service`, `simulation-service`, and disruption cases, attaching `source`, `sourceAsOf`, `retrievedAt`, and `freshness` per fact category.
  3. Inject minimized `JourneyContext` into Spring AI copilot per request; guarantee chat memory cannot override fresher backend facts, and never include full PNR/payment details in model context.
- **Verification:** Cross-user denial tests, multi-journey ambiguity tests, stale-source indicator tests, and memory-vs-fresh-API precedence tests.

#### T16 — Rebuildable Smart Journey Timeline (`Feature 12`)
- **Notion Feature:** `12 — Smart Journey Timeline`
- **Files:** `V7__journey_timeline_projection.sql`, `TimelineItemEntity`, `TimelineProjector`, `TimelineEventConsumer`, `JourneyController` (`GET /api/v1/journeys/{id}/timeline?sinceVersion=...`).
- **Implementation:**
  1. Forward-only projection table indexed by `(journey_id, event_version)` and `user_id`.
  2. Idempotent Kafka consumer with monotonic `aggregateVersion` guard so duplicate or out-of-order events cannot regress milestone state.
  3. Deterministic milestone ordering + UTC/IST timezone normalization + rebuild endpoint/command from `booking-service` + disruption history.
- **Verification:** Out-of-order event, duplicate event, itinerary change rebuild, and owner-only read tests.

---

### Phase 4 — Disruption Intelligence & Notification Delivery Hardening

#### T17 — Operational Disruption Case & Active-Segment Impact Engine (`Feature 02`)
- **Notion Feature:** `02 — Railway Disruption Intelligence Engine`
- **Files:** `V8__disruption_cases.sql`, `OperationalSignalAdapter`, `DisruptionCaseService`, `PassengerImpactCalculator`, `BookingServiceClient.java`, `DelayImpactTrigger.java`, `DelayImpactCandidateGenerator.java`.
- **Implementation:**
  1. Normalize and deduplicate `simulation.delay.event`, `simulation.train.state`, and cancellation signals using `(sourceEventId, payloadHash, observedAt)` and monotonic version checks; quarantine malformed signals.
  2. Persist versioned `DisruptionCase` + `ImpactAssessment` (`ruleVersion`, `evidenceRefs`, `sourceFreshness`).
  3. Query `booking-service` for **active** bookings matching exact `trainNumber`, `journeyDate`, and affected route segment (fixing broad historical/train-only fan-out).
  4. Emit versioned `insight.disruption.v1` through the transactional outbox.
- **Verification:** Duplicate/out-of-order signal tests, stale-source `MONITORING`/`UNKNOWN` tests, and segment-scoped booking match tests.

#### T18 — Notification Preferences, Urgent Hard Caps & Trigger Verification (`Feature 13`)
- **Notion Feature:** `13 — Notification Preferences & Delivery Intelligence`
- **Pre-check:** Inspect `user-service` & `notification-service` notification preference and receipt contracts; inspect `train-catalog-service` `SeatAllocationRepository.findExpiredHolds` for hold expiry.
- **Files:** `V9__notification_preferences_and_decisions.sql`, `DeliveryGate.java`, `FrequencyCapStore.java`, `NotificationPreferenceController` (`/api/v1/me/notification-preferences`), `AbandonedSeatHoldTrigger.java`, `notification-service` receipt consumer/contract if needed.
- **Implementation:**
  1. **Remove "TIME_SENSITIVE never capped":** Replace `FrequencyCapStore` bypass (`severity == TIME_SENSITIVE -> false`) with a separately configured hard urgent quota + deduplication window + persisted `SuppressionReason`.
  2. Owner-scoped preferences API (topics, channels, quiet hours with timezone/DST handling, consent version). Never fall back to `allowAllDefault()` without explicit approved critical-safety policy.
  3. Fix `AbandonedSeatHoldTrigger`: either implement real scheduled expiry emission in `train-catalog-service` (calling `findExpiredHolds` and publishing `SeatHoldExpired` to `inventory.events`) or disable the dead trigger behind `engagement.triggers.abandoned-hold-enabled=false`.
- **Verification:** Quiet-hours/DST boundary tests, urgent hard-cap saturation tests, preference ownership tests, and abandoned-hold trigger integration test.

---

### Phase 5 — Alternative Journeys & Conditional Rebooking

#### T19 — Read-Only Deterministic Alternative Journey Engine (`Feature 04`)
- **Notion Feature:** `04 — Alternative Journey & Rebooking Assistant`
- **Files:** `AlternativeSearchService`, `AlternativeRanker`, `AlternativeController` (`/api/v1/journeys/{id}/alternatives`), `GatewayRoutesConfig.java`.
- **Implementation:**
  1. Retrieve real train/route/availability/fare quotes from `train-catalog-service`.
  2. Apply hard eligibility filters (date, origin/destination segment coverage, valid transfer buffer, availability, class).
  3. Score and tie-break deterministically in Java (total duration, arrival delta, confirmed seats, transfers, fare); attach `sourceAsOf` and `expiresAt` on every quote. AI generates readable comparison summaries only.
- **Verification:** Tests proving expired/unavailable options are filtered, ranking/tie-breaks are deterministic, and AI cannot invent options or override fares.

#### T20 — Conditional Assisted Rebooking Orchestration (`Feature 04`)
- **Pre-check (Mandatory Gate):** Inspect `booking-service` and `payment-service` APIs to confirm whether idempotent rebooking/exchange, atomic inventory swap, and refund/fare-difference reconciliation exist.
- **Implementation:**
  - **If write APIs are NOT safe/complete:** Keep Feature 04 in **Explore / Official Handoff** mode (deep link to existing booking flow with pre-filled verified train/date/class).
  - **If write APIs ARE verified:** Implement state machine `PREVIEW → CONFIRM → REVALIDATE → SUBMIT → RECONCILE` with server-generated `idempotencyKey`, fresh quote/availability check, explicit user confirmation token, outbox audit, and unknown-outcome reconciliation job.
- **Verification:** Duplicate-submit idempotency tests, expired-quote rejection tests, and price/seat-changed-during-confirm tests.

---

### Phase 6 — Governed AI Capabilities (`Features 05, 06, 07`)

#### T21 — Governed RAG & Scoped Semantic Cache (`Feature 07`)
- **Files:** `KnowledgeBaseIngestionService.java`, `docs/knowledge` / `resources/knowledge/*.md`, `V10__rag_knowledge_registry.sql`, `ChatMemoryConfig.java` / `AiChatService.java`, `RagRetrieverService`.
- **Implementation:**
  1. Replace single Redis `knowledge_ingested` flag with a `knowledge_document` registry (`documentId`, `ownerTeam`, `version`, `contentHash` SHA-256, `language`, `effectiveFrom`/`To`, `reviewDueAt`, `status`).
  2. Re-ingest only changed documents, attach version/effective-date metadata to chunks, safely delete/expire superseded chunks, and support rollbackable index versioning.
  3. Enforce metadata filters (`active`, `locale`, `effectiveDate`), citation validation against retrieved chunk IDs, and explicit abstention when retrieval confidence is weak/conflicting.
  4. Scope Redis semantic cache strictly to non-personalized FAQ/policy intents, keying by `locale + knowledgeVersion + promptVersion` with bounded TTL and cache invalidation on re-ingestion; bypass cache for live/personalized queries.
- **Verification:** Hash-change re-ingest tests, expired-doc exclusion tests, citation validity checks, and cross-user/live-query cache-bypass tests.

#### T22 — Bounded Agentic Workflow Orchestrator (`Feature 05`)
- **Files:** `WorkflowRegistry`, `WorkflowDefinition`, `BoundedWorkflowRuntime`, `V11__workflow_executions.sql`, `AiConciergeServiceImpl.java`.
- **Implementation:**
  1. Registry of approved multi-step workflows (e.g., disruption assessment + alternative search + timeline explanation) with `maxSteps`, `deadlineMs`, `tokenBudget`, `costBudget`, `allowedTools`, and `confirmationRequired`.
  2. Pre-execution policy check + per-step budget/deadline enforcement + schema validation + deterministic outage fallback.
- **Verification:** Step-limit/deadline abort tests, unapproved-tool rejection tests, and replay side-effect safety tests.

#### T23 — Multilingual, Voice & Document Intake (`Feature 06`)
- **Pre-check:** Confirm supported languages, provider STT/TTS/OCR capabilities, and media retention policy.
- **Files:** `LanguageEntityNormalizer`, `SpeechAdapter` / `VoiceIntakeController`, `DocumentExtractionService` (`UNVERIFIED` preview → `booking-service` / `train-catalog-service` verification), media cleanup job.
- **Implementation:**
  1. Normalize multilingual/Hinglish text while preserving exact station codes, train numbers, and masked PNRs.
  2. Bounded audio upload (size/duration/consent), editable low-confidence transcript confirmation, and text fallback when STT/TTS fails.
  3. Document/ticket OCR returns masked extracted fields marked `UNVERIFIED` until confirmed by passenger and verified against `booking-service`. No raw audio/document retention by default.
- **Verification:** Entity-preservation tests, oversized/low-confidence rejection tests, and unverified-OCR blocking tests.

---

### Phase 7 — Accessibility & Staff Intelligence Dashboard (`Features 14, 15`)

#### T24 — Accessibility-Aware Journey Assistance (`Feature 14`)
- **Files:** `V12__accessibility_profiles_and_attributes.sql`, `AccessibilityEvaluator`, `AccessibilityPreferenceController`, integration with `StationIntelligenceService` & `AlternativeRanker`.
- **Implementation:**
  1. Opt-in, editable, deletable accessibility needs profile (`stepFreeRequired`, `wheelchairSpaceRequired`, `assistanceRequired`, `lowVisionSupport`, `hearingSupport`) — never inferred.
  2. Deterministic `PASS` / `FAIL` / `UNKNOWN` evaluator applied as hard filter **before** alternative ranking; missing/stale facility attribute always evaluates to `UNKNOWN`, never `PASS`.
  3. Assistance request handoff enabled only if a confirmed backend API exists.
- **Verification:** Tests proving missing facility data yields `UNKNOWN` (never `PASS`), `FAIL` excludes ineligible alternatives, and profile deletion works.

#### T25 — Staff Railway Intelligence Dashboard (`Feature 15`)
- **Files:** `MetricCatalog` (metric IDs, formulas, owners, SLA), `AnalyticsServiceImpl.java`, `NarrativeClaimValidator`, `InsightController.java`.
- **Implementation:**
  1. Reconcile dashboard KPIs against validated PostgreSQL/InfluxDB/outbox sources with bounded query windows, pagination, and `snapshotAsOf`.
  2. Restrict to `ROLE_ADMIN` / `ROLE_OPERATOR` / `ROLE_ANALYST` (excluding passenger PII by default).
  3. Validate AI-generated operational narrative claims/numbers against the supplied `MetricSnapshot` IDs before returning.
- **Verification:** RBAC tests, KPI reconciliation tests, stale-snapshot tests, and narrative numeric-mismatch rejection tests.

---

### Phase 8 — Frontend UI/UX Implementation & Rollout (`../frontend` + `Feature 16`)

> Note: Before starting Phase 8 edits, read `16 — UI/UX Implementation Guide (Frontend Team Handoff)` (`40a90ed2-36da-8120-a2c0-dd6b85ede262`) line by line to verify every UI token, breakpoint, and copy rule.

#### T26 — Frontend Shared Safety, Freshness & Privacy Primitives
- **Files:** `../frontend/src/api/`, `../frontend/src/components/`, `../frontend/src/features/auth/`.
- **Implementation:**
  1. Build shared `DataFreshnessBadge` (`LIVE`, `CACHED`, `STALE`, `UNKNOWN`, formatted `asOf`) and standard `Loading` / `Empty` / `Error` / `Unavailable` / `Partial` state components.
  2. Typed API wrappers around `ApiResponse<T>` / `PageResponse<T>` for all new/updated Insight endpoints.
  3. Fix PII retention in `localStorage`/`sessionStorage` and ensure logout clears all user/trip/AI chat storage keys.
- **Verification:** `npm run test` + component/unit tests for freshness/error/storage cleanup.

#### T27 — Passenger & Staff Feature Views (`Feature 16`)
- **Files:** `../frontend/src/features/ai/`, `features/trips/`, `features/search/`, `features/account/`, `features/admin/`, `features/operations/`.
- **Implementation:**
  1. **Copilot (`features/ai`)**: Journey selector, source/freshness pills, clarification prompts, editable voice transcript / unverified OCR preview, explicit limitations.
  2. **Smart Journey Timeline & Disruption Banner (`features/trips`)**: Chronological milestones, disruption reason & `asOf`, bounded polling/STOMP updates with offline fallback.
  3. **Alternative Journeys (`features/trips` / `features/search`)**: Deterministic comparison cards with quote `expiresAt` countdown; official handoff or explicit confirmation step (no optimistic booking success).
  4. **Station Intelligence & Accessibility (`features/search` / `features/account`)**: List/text alternative alongside any map view, explicit `PASS`/`FAIL`/`UNKNOWN` badges, opt-in accessibility & notification preference controls.
  5. **Staff Intelligence Dashboard (`features/admin` / `features/operations`)**: Bounded KPI cards, `snapshotAsOf`, reconciled definitions, validated AI narrative.
- **Verification:** `npm run test`, `npm run lint`, `npm run build`, keyboard navigation + contrast (`WCAG 2.2 AA`) audit.

#### T28 — Load/Latency Verification, Canary Rollout & Documentation Sync
- **Implementation:**
  1. Verify all independent feature kill switches (`LLM`, `RAG`, `predictions`, `engagement`, `delivery`, `rebooking`).
  2. Run load/latency benchmarks on chat, tool calls, outbox throughput, and timeline queries.
  3. Update [API_INTEGRATION_GUIDE.md](file:///d:/VK18/My%20Projects/RailConnect/backend/docs/api/API_INTEGRATION_GUIDE.md), [INSIGHT_SERVICE_COMPLETE_SPEC_AND_STATUS.md](file:///d:/VK18/My%20Projects/RailConnect/backend/docs/INSIGHT_SERVICE_COMPLETE_SPEC_AND_STATUS.md), and Postman/OpenAPI docs.

---

## 5. Unresolved Decisions to Verify Before Dependent Tasks (Do Not Invent)

1. **External MCP Requirement:** Confirm if any external MCP client needs Streamable HTTP MCP now; otherwise keep thin `@Tool` adapters (`T09`).
2. **Guest Chat Product Policy:** Confirm whether unauthenticated `/api/v1/ai/chat` should use signed opaque guest tokens or require login (`T08`).
3. **Feedback Topic Contract:** Confirm whether `feedback-service` (`feedback.events`) and `insight-service` (`review.events`) should unify on `KafkaTopics.FEEDBACK_EVENTS` (`T10`).
4. **Abandoned Seat Hold Event:** Confirm whether `train-catalog-service` should run a scheduled expiry job calling `SeatAllocationRepository.findExpiredHolds` or disable `AbandonedSeatHoldTrigger` (`T18`).
5. **Rebooking Write Support:** Confirm whether `booking-service` / `payment-service` will expose idempotent rebooking/exchange APIs or stay read-only handoff (`T20`).
6. **Station Facility & Accessibility Data Owners:** Confirm authoritative source/owners for station amenities, accessibility attributes, and live crowd feeds (`T14`, `T24`).
7. **SLOs, Retention & Urgent Quotas:** Confirm chat/memory retention periods, stale-data thresholds per category, and exact urgent notification daily/hourly caps (`T08`, `T18`).

---

## 6. Global Release Gates & Implementation Tracker

**Global Release Gates (All 8 Required for Production Release):**
1. API/event contracts and resource ownership verified.
2. Authentication, authorization, privacy, and prompt-injection tests pass.
3. Deterministic domain rules and source freshness tests pass.
4. AI golden evaluation passes with no critical grounding/tool/security failure.
5. Idempotency, outbox/inbox, retry, timeout, and crash-recovery tests pass.
6. Redacted dashboards, metrics, and SLO alerts are active.
7. Frontend UI handles loading, stale, unknown, partial, offline, and error states.
8. Feature flags, canary checks, rollback, and kill switches are verified.

| Task | Feature(s) | Status | Verification Evidence |
| :--- | :--- | :--- | :--- |
| T01–T04 | Baseline / `01` | **Verified** | Commits `11c12d0`, `33a8271`, `9a8c6cc` |
| **T05** | `01` | **Verified** | `railconnect-common` (8/8), `insight-service` (62/62, excl. Docker test), `payment`/`user`/`booking` exit 0 |
| T05b | `01` | **Verified** | Restrict `/rag/reingest` + `health.show-details` across all services — `insight` 63/63 (excl. Docker), `gateway` 18 (1 skipped), `feedback` 5, `notification` 20, `catalog` 89, `booking`/`payment`/`user` exit 0, `sim` compiles |
| **T06** | `01`, `02` | **Verified** | Removed the train-number-tier 5/20-minute fallback entirely. `insight-service` 74/74 (excl. Docker test) — 10 new tests in `DelayPredictionFallbackTest` assert no fabricated delay for prefixes `12`/`22`/`20`, `INSUFFICIENT_DATA` when no fresh signal and no history, stale signals treated as absent, zero `DELAY_ALERT` on insufficient data, and that AI cannot alter an observed delay/risk. |
| **T07** | `01`, `02` | **Verified** | Removed the fabricated analytics dashboard (14,520 bookings / ₹18.25M / 48,500 users) and the hardcoded `50000` active-user count. `AnalyticsDashboardDto` gained `status`/`hasData`/`activeUsersAvailable`/`asOf`/`message` (backward-compatible). No snapshot now returns `INSUFFICIENT_DATA` with zeroed metrics, and AI insight generation is skipped entirely rather than reasoning over absent KPIs. `insight-service` 80/80 (excl. Docker test) — 6 new tests in `AnalyticsNoFabricationTest`. |
| **T08** | `01`, `02` | **Verified** | AI no longer selects or orders recommendations. Model output is filtered so only trains present in the catalog candidate set survive (grounded on `trainId`, not a coincidentally matching number), and survivors are re-sorted by a deterministic comparator (shortest duration, train-number tie-break) shared with the rule-based path. `insight-service` 88/88 (excl. Docker test) — 8 new tests in `RecommendationDeterminismTest`. |
| T09a | `01`, `05` | **Verified** | Retryable-only provider failover. New `AiFailureClassifier` distinguishes transient failures (timeouts, 429/408, 5xx, connection errors, wrapped transport errors) from deterministic ones (400/401/403/404/422, validation, config, unknown). `AiChatService.withFailover` now fails over only on the former; a rejected request surfaces its real cause and never touches the second provider. `insight-service` 104/104 (excl. Docker test) — 15 tests in `AiFailureClassifierTest` plus a failover-wiring test asserting the fallback provider is never called. |
| T09b | `01`, `05` | **Verified** | Intent/tool allowlist and per-turn budgets. New `ai/policy` package: deterministic `AiIntentClassifier` (injection attempts → `OUT_OF_SCOPE`), `AiToolPolicy` (allowlist per intent — an unmapped intent gets no tools), `AiTurnBudget` (deadline/steps/tokens), `AiTurnDecision`, and `AiPolicyService` as the single decision point. Concierge evaluates policy **before** any model call, so a refused turn costs zero tools and zero tokens. `insight-service` 120/120 (excl. Docker test) — 16 new tests. |
| T09c | `01`, `05` | **Verified** | Tool-level allowlist enforcement. Corrected the policy, which had mapped four tool names that do not exist (`searchTrains`, `getTrainSchedule`, `getTrainRunningStatus`, `getStationInfo`) — the allowlist was therefore a no-op. `AiToolPolicy` now validates its names against the real `@Tool` methods at startup (boot failure on mismatch) and exposes a static lookup usable by singleton tools. Every `RailwayTools` method re-checks the turn's intent before any I/O, so a prompt naming an unattached tool is refused rather than executed. `TRAIN_STATUS` is honestly empty — no running-status tool exists. |
| T09d | `01`, `05` | **Verified** | Full-suite verification with infrastructure running (Docker up). The previously excluded `EngagementDelayScenarioIntegrationTest` now runs and passes, so **no tests are excluded** anywhere. Fixed two pre-existing failures only reachable once the full platform could run: `TrainOperationControllerTest.scheduleTrain` stubbed `findById` while `ensureSimulationExists` guards on `existsById`, so a present simulation was rejected; the resulting dead stubs were removed. **All 10 modules green: 507 tests, 0 failures.** |
| T09e | `01`, `05` | **Verified** | Closed the three gaps flagged at T09d. (1) **Input bounds:** new `AiInputBounds` validates station codes, travel dates (not past, ≤120 days ahead), travel classes, 10-digit PNRs and `maxResults`; every `RailwayTools` method validates before any I/O, so a hallucinated argument cannot become a malformed downstream request. (2) **Budgets are now live:** the budget is bound on `ToolCallerContext` and each tool charges a step via `consumeBudget()`, and `AiChatService` records provider token usage from `ChatClientResponse` metadata — the interception point is the tool methods themselves, so no custom advisor is needed. (3) **RAG injection boundary:** new `RetrievedContentSanitizer` defangs instruction-like lines in retrieved chunks and wraps them in `<retrieved_reference>` delimiters, with an explicit untrusted-data directive added to the system prompt (`SafeGuardAdvisor` screens only the user prompt). `insight-service` 160/160. |
| T09f | `05` | **Verified** | Latency benchmarks no longer flake under load. The three wall-clock assertions in `AllocationBenchmarkTests` used strict comparisons and failed intermittently (51.6 ms vs a 50 ms budget) with unchanged algorithm code. They now assert against the budget x 1.5 load tolerance and print a note when a run lands between target and tolerance. Verified the bound still bites: tightening the tolerance to 0.01 fails all three loudly. Stable across 3 consecutive runs (ComplexPath 29.6-32.2 ms). |
| T10a | `10` | **Verified** | Event contract alignment and at-least-once correctness. **Contract break fixed:** feedback-service publishes `FeedbackSubmitted` on `feedback.events`, but insight-service listened on `review.events` and recognised only `ReviewSubmitted` — review activity was silently never consumed (nothing failed; the events simply never arrived). Both topics and all three event types are now handled, and `entityIdFor` resolves `reviewId` (previously review events projected with a null entity id). **Idempotency inverted:** `IdempotencyGuard` split into `isAlreadyProcessed` / `markProcessed` / `claimForProcessing`; the listener now marks *after* success, so a failure is retried and dead-lettered instead of being permanently marked done and lost. **No more swallow:** a processing failure propagates to the container's error handler rather than being logged and committed. **DLQ added:** `KafkaErrorHandlingConfig` retries with bounded exponential backoff then routes to `insight.dlq` (new `KafkaTopics.INSIGHT_DLQ` constant), with deserialization/conversion failures marked non-retryable. `insight-service` 173/173 — 13 new tests. |
| T10b | `10` | **Verified** | Transactional outbox. `V5__outbox_and_inbox.sql` adds `outbox_event`, `event_failure` and `replay_job` with a status CHECK constraint and partial indexes. `InsightEventProducer` no longer publishes to Kafka — it writes a durable outbox row in the caller's transaction (`REQUIRED`), so the intent to publish survives a crash; serialisation failure now propagates instead of being swallowed. `OutboxPublisherScheduler` polls on a fixed delay, leases a batch atomically (`FOR UPDATE SKIP LOCKED`, reclaiming expired leases), publishes via `KafkaOutboxMessagePublisher` **waiting for the broker ack**, and applies capped exponential backoff, terminally failing to a retained `FAILED` row for replay. Transactional methods live on a separate `OutboxDeliveryTransactions` bean because self-invocation would bypass the Spring proxy and silently run with no transaction. **Verified against live PostgreSQL** (opt-in `-Doutbox.schema.test=true`): migration applies, columns/CHECK/native claim query and lease semantics all confirmed. `insight-service` 201/201 (5 opt-in schema tests skipped by default). |
| T10c | `10` | **Verified** | Closed the three remaining T10 items. (1) **Durable inbox:** `V6__processed_event_inbox.sql` adds `processed_event` + `consumed_event_failure`; new `ProcessedEventInbox` keeps Redis as a fast path and PostgreSQL as the authority, so the "event recorded" row commits in the *same transaction* as the projection writes — two stores cannot commit together, which is why Redis alone could never make that atomic. `ActivityEventListener` is now `@Transactional` at the entry boundary. (2) **Operator replay:** `EventReplayController` (`@RequireRoles({ADMIN, OPERATOR})`) exposes outbox summary, failures, replay history and replay; only terminally-`FAILED` rows are eligible, the batch is bounded to 500, and the requester is taken from the authenticated principal — never the request body, which could be forged to misattribute the audit trail. (3) **Envelope versioning:** `EnvelopeSchemaVersion` refuses any version it has not been reviewed against (exact match, including newer minors), so a producer ahead of this deployment cannot have its events silently misread. `insight-service` 232/232 incl. live-DB schema tests. |
| T10d | `10` | **Verified** | Closed the three flagged gaps. (1) **Crash recovery proven:** `OutboxCrashRecoveryIntegrationTest` commits a row, abandons it (simulating a process dying between the business commit and the publish), and confirms a fresh poller instance recovers it; also covers expired-lease reclaim, live-lease protection, durable state transitions, and that FAILED rows stop being retried but are retained for replay. (2) **DLQ failures recorded:** `ConsumedEventFailureEntity`/Repository + wiring in `DeadLetterPublishingRecoverer`, so a dead-lettered event is visible in the database rather than only inside a Kafka topic an operator cannot query. (3) **Retention scheduled:** `ProcessedEventRetentionJob` prunes the durable inbox daily (P30D default, configurable cron), with failures logged and contained. |
| T11a | `09` | **Verified** | Telemetry redaction. New `observability/TelemetryRedactor` (allowlist of publishable attribute names + a forbidden set that always loses; value redaction for PNR, email, phone, JWT and secret assignments) and `SafeMeterRegistry`, the only sanctioned metric API — a disallowed tag name is dropped and a sensitive value is redacted before it reaches the registry. **Found and fixed a production-breaking bug in the same pass:** `OutboxEventEntity.payload` was mapped as a plain String against a `jsonb` column, so Hibernate bound it as `varchar` and PostgreSQL rejected every UPDATE — the outbox could never mark a row PUBLISHED, meaning nothing was ever delivered. Fixed with `@JdbcTypeCode(SqlTypes.JSON)`; the new `OutboxCrashRecoveryIntegrationTest` (9 tests, real PostgreSQL) is what exposed it. |
| T11b | `09` | **Verified** | W3C Trace Context propagation. `TraceContext` implements the W3C `traceparent` format (32-hex trace id, 16-hex span id, validation rejecting all-zero and uppercase ids) rather than inventing a private format, so these headers interoperate with any W3C-compatible collector added later. `TraceContextFilter` extracts/continues an inbound trace or starts one, binds it to MDC and echoes it back. `MessagingTraceContext` carries trace + correlation across Kafka as transport headers — expressed in plain strings and a Map so `kafka-client` is not forced onto all nine services. `KafkaOutboxMessagePublisher` stamps them on send; `ActivityEventListener` restores them (and clears in a `finally`, since consumer threads are pooled). |
| T12 | `08` | **Verified** | AI golden evaluation suite and release gate. `PromptVersion` registers every prompt and the tool schema as `name@major.minor.patch`, so an evaluation result is attributable to the exact prompt that produced it. `eval/golden_cases.json` holds 15 cases across all eight documented scenarios (deterministic ranking, station aliasing, malformed date, Hinglish/typos, out-of-scope refusal, prompt injection via user text **and** via retrieved content, live-API-down abstention, PNR ownership denial ×2, malformed PNR, fabricated delay/analytics refusal, retryable-only failover, budget enforcement). `AiGoldenEvaluationTest` (68 tests) asserts deterministic security properties — tool allowlists, refusals, grounding, budget — never model phrasing, and runs hermetically with no provider or live backend. **Verified as a real gate:** injecting a tool-isolation regression made the suite fail with a precise message, and the restore was clean. |
| T13 | `08` | **Verified** | CI/CD hardening. (1) Tests are now an explicit step in `reusable-build-service.yml` instead of being folded into `package`, plus a guard that fails if surefire produced no reports or zero tests — a module with no tests is a gate that cannot fail. (2) The job summary no longer hardcodes "Successfully Built & Tested"; it runs last (`if: always()`) and reports the actual job status. (3) `simulation-service` — previously **absent from CI entirely**, so its 95 tests never ran in the pipeline — now has a job and a path filter. (4) No frontend job: the frontend lives in its own repository with its own PR and pipeline, so this workflow covers the 10 backend modules only. Verified: both workflows parse as valid YAML; 10 backend jobs, no frontend dependency. |
| T14 | `11` | **Verified** | Station intelligence. **Pre-check found the spec's assumptions did not hold:** `StationDto` has no alias field, there is no facility registry, and there is no station alert endpoint — so all three were built. `V7__station_intelligence.sql` adds `station_facility` (status CHECK, one current row per station+category) and `station_alias` (unique normalised form). `StationIntelligenceService` resolves canonical codes via the catalog then the alias table, and reports **every** facility category with an explicit trust state — `UNKNOWN` when no registry entry exists, `STALE` when the validity window has passed — so "we do not know" is never rendered as "the station has no lift". Crowd level is always null and `alertsAvailable` is always false because **no authoritative feed exists**; reporting a plausible number would be the fabrication the blueprint forbids. **A routing conflict was caught and avoided:** `/api/v1/stations/**` already routes to train-catalog-service, so the new endpoints live under `/api/v1/ai/stations/**` (already routed to insight-service) rather than shadowing them. `insight-service` 363/363 incl. live-DB schema tests for V7. |
| T15 | `03` | **Verified** | Request-scoped journey context. **Pre-check confirmed** `GET /api/v1/bookings/my` exists and returns `PageResponse<BookingDto>`, owner-scoped. New `journey/` package: `Fact<T>` carries value + source + `sourceAsOf` + `retrievedAt`, where an **unknown age is not treated as fresh** — the point of tracking freshness is to avoid presenting an unverified reading as current. `JourneyContextService` forwards the caller identity so **booking-service scopes the query** rather than this service filtering afterwards (which would hold other passengers' data in memory); resolves an explicit id only if it appears in the caller's own list, so "not yours" and "does not exist" are indistinguishable; and returns a **structured ambiguity prompt** when several journeys are active rather than guessing. Cross-user access returns 404, not 403 — "forbidden" would confirm the booking exists. `JourneyContext.toPromptContext()` **excludes PNR and fare** by construction and tells the model backend facts take precedence over conversation, so chat memory cannot override fresher facts. Disruption is an explicit unavailable fact because no source is wired yet. `insight-service` 404/404. |
| T16 | `12` | **Verified** | Rebuildable smart journey timeline. `V8__journey_timeline_projection.sql` adds `journey_timeline_item` (time-kind CHECK, one row per journey+milestone) and `journey_timeline_cursor`. `TimelineProjector` is correct under at-least-once **unordered** delivery via two guards: a monotonic `aggregateVersion` so a late-arriving older event cannot regress a milestone, and a milestone-uniqueness constraint so redelivery updates rather than appending a duplicate. A cursor table holds the applied version so out-of-order events are rejected by comparing one number instead of reading the whole projection. `timeKind` (SCHEDULED/ACTUAL/ESTIMATED) travels with each item so an estimate is never displayed as an actual; times are stored UTC with IST as a rendering concern. `reset()` deletes items **and** the cursor — leaving the cursor would make every replayed event look stale and the rebuild would silently produce an empty timeline. Owner-only reads; `sinceVersion` supports incremental polling. `insight-service` 404/404 incl. live-DB schema tests for V8. |
| T17 | `02` | **Verified** | Disruption case engine and segment-scoped impact. `V9__disruption_cases.sql` adds `disruption_case` (dedupe index on `(source_event_id, payload_hash, observed_at)`, type/status CHECKs, monotonic `signal_version`), `impact_assessment` (impact CHECK, `rule_version`, `evidence_refs`, `source_freshness`) and `quarantined_signal`. **Fixed the broad fan-out:** `DelayImpactTrigger` matched on train number alone, so a delay today notified every passenger who had *ever* booked that train; `PassengerImpactCalculator` now requires exact train **and** matching service date **and** route-segment overlap. Three properties enforced: **deduplication** (a redelivery is ignored, a genuinely new observation at a later time is not), **monotonic ordering** (a late older signal cannot regress a case), and **quarantine not discard** (an uninterpretable signal is recorded so a malformed producer is discoverable). A stale observation becomes `UNKNOWN` rather than a current disruption; an undeterminable date yields `UNKNOWN`, never `NOT_IMPACTED` — "we could not tell" must not be reported as "you are fine". `insight-service` 431/431 incl. live-DB schema tests for V9. |
| T18 | `13` | **Verified** | Notification preferences, urgent hard caps, trigger verification. **Pre-check confirmed:** `UserPreference` exists in user-service with email/SMS/push booleans, and `findExpiredHolds` is declared in `SeatAllocationRepository` but **never called** anywhere - dead code, as the plan suspected. **Fixed both TIME_SENSITIVE bypasses.** (1) `FrequencyCapStore` exempted urgent notifications entirely with a `Duration.ZERO` window, so the cap could never trigger even if set; urgent now has its own configured quota (default 6/day, deliberately higher than standard) and a real window - each urgent message is individually justified, but unbounded urgent traffic trains passengers to ignore the channel. (2) `DeliveryGate` returned `allowAllDefault()` for urgent when user-service was down, **assuming consent** for a user whose actual preference might be an explicit opt-out, during exactly the outage most likely to generate urgent traffic; it now falls back to last-known-good (a real user choice) and otherwise fails closed. `V10__notification_preferences.sql` adds `notification_preference` (quiet hours as local wall-clock + IANA zone, consent version) and `delivery_decision` (outcome CHECK, `suppression_reason`). `QuietHours` is **DST-correct** - storing UTC would move a user window by an hour twice a year. `AbandonedSeatHoldTrigger` defaults to **disabled**: it requires `EXPIRED`/`TIMEOUT` but train-catalog only emits `RELEASED`/`USER_RELEASED`. Preference API is `/api/v1/me/notification-preferences` with **no user id in the path**. `insight-service` 447/447 incl. live-DB schema tests for V10. |
| T19 | `04` | **Verified** | Read-only deterministic alternative engine. `AlternativeSearchService` fetches real quotes from train-catalog-service via `GET /api/v1/trains?origin=&destination=&travelDate=` and applies **hard eligibility filters before ranking** - the original train excluded, an already-departed train removed, a train not quoting the requested class removed. A filter that only lowered a score would let an ineligible option surface when better ones are scarce, and a train that has left is not a worse answer, it is not an answer. `AlternativeRanker` scores with fixed weights and a **total-order tie-break chain** (score, arrival delta, transfers, fare, train number): without the final comparison, equal-scoring options could return in a different order per call, making the result untestable and confusing to a passenger who sees it change. A null fare sorts last rather than comparing as zero, so an unpriced option never looks cheapest. Every quote carries `sourceAsOf` and `expiresAt` - a fare is a point-in-time observation. **Fare is left null rather than invented**: the catalog availability payload carries no fare, and quoting a made-up price for a journey about to be booked is the fabrication the blueprint forbids. An unreachable catalog returns `available=false`, distinct from "no alternatives exist". AI may summarise; it cannot add, remove, reprice or reorder. `insight-service` 486/486. |
| T20 | `04` | **Verified** | **Mandatory gate ran and resolved to Explore / Official Handoff mode.** The pre-check inspected booking-service and payment-service for the three required capabilities: (a) idempotent rebooking/exchange - **absent**, booking-service exposes create/confirm/cancel only, with no rebook, exchange, swap or modify operation anywhere; (b) atomic inventory swap - **absent**; (c) refund/fare-difference reconciliation - **partial**, refunds are idempotent and state-machined but there is no fare-difference concept. The gate therefore fails, and the specification instructs handoff mode. `RebookingHandoffService` builds a deep link into the existing booking flow with the verified train, date and class pre-filled, rejecting a malformed date rather than passing it through. The `Mode` enum carries the decision in the API contract so a client can see which behaviour it gets. **Why not implement the state machine anyway:** with no exchange endpoint to SUBMIT to and no atomic swap, every step after REVALIDATE would be simulated - and a rebooking that appears to succeed while leaving a passenger with two bookings, or none, is materially worse than a link to the flow that actually works. |
| T21 | `07` | **Verified** | Governed RAG and scoped semantic cache. **Pre-check found** ingestion keyed only on a single Redis boolean (`knowledge_ingested`), which could answer one question - "has anything ever been ingested?" - and therefore never re-ingested a changed document, never expired a withdrawn policy, and could not say which version the model cited. `V11__rag_knowledge_registry.sql` adds `knowledge_document` (ownerTeam, version, SHA-256 `contentHash`, language, effective window, `reviewDueAt`, status CHECK, monotonic `indexVersion`) and `knowledge_chunk` (per-chunk rows with denormalised version and window, so superseded chunks are deleted by id rather than left in the vector store for the model to cite). `KnowledgeRegistryService` re-ingests only on a content-hash change, advances the index version so the previous one is identifiable, and treats `WITHDRAWN` as a state rather than a delete - a retracted policy must stop being retrievable immediately, but the record of what was published and when has to survive for audit. `CitationValidator` rejects a citation that does not trace to a retrieved chunk (the same failure as inventing a fact, but harder to spot because a citation lends it authority) and reports `INSUFFICIENT`/`CONFLICTING` rather than answering from weak or contradictory retrieval. `SemanticCacheScope` is an **allowlist** - a semantic cache matches on meaning, so it would return one passenger's answer to another's similar-sounding question; only `RAILWAY_POLICY` and `STATION_INFO` are cacheable, and every personalized or live intent bypasses. The key includes locale, knowledge version and prompt version, so a re-ingestion or prompt change invalidates cached answers. |
| T22 | `05` | **Verified** | Bounded agentic workflow orchestrator. `WorkflowDefinition` declares every bound (`maxSteps`, `deadlineMs`, `tokenBudget`, `costBudgetMicros`, `allowedTools`, `confirmationRequired`) rather than taking them at the call site, so a workflow cannot run with looser limits than it was approved for; a definition whose declared steps exceed `maxSteps` is refused at construction because it could never complete. `WorkflowRegistry` refuses any unregistered workflow - the set of permitted agentic behaviours is a reviewed list - and validates every tool name against `AiToolPolicy.registeredToolNames()`. **A real bug found here:** the first implementation derived tool names by reflecting over `@Tool` annotations, but those carry only a `description` (the name is the Java method name), so discovery returned an empty set and every workflow failed validation; it now reuses the policy's list, keeping one definition of "the known tools" instead of two that can disagree. `BoundedWorkflowRuntime` checks every bound **before** each step (a limit checked only at the end is not a limit - the spend has already happened), rejects a step calling a tool outside the allowlist without calling it, records consumption even for a failed step, and treats a **side-effecting step as non-replayable** because repeating a booking is not made idempotent by the workflow being retried. `ABORTED` is deliberately distinct from `FAILED`: stopping on a bound is correct behaviour, and collapsing the two would make a correctly-bounded run look broken. `V12__workflow_executions.sql` records each run with the bounds it ran under and each step, so a runaway execution is diagnosable. |
| T23 | `06` | **Verified** | Multilingual, voice and document intake. **Pre-check answered the capability question:** `spring-ai-openai` 2.0.1 does expose `TranscriptionModel`/`OpenAiAudioTranscriptionModel` and `OpenAiAudioSpeechModel`, so STT and TTS exist â€” but **no OCR capability is available from either configured provider**, so rather than invent extraction the service accepts supplied text and enforces the rule that matters regardless of provenance. `LanguageEntityNormalizer` normalizes Hinglish and mixed-script input while **preserving exact station codes, train numbers and PNRs** â€” folding case or stripping punctuation across the whole string would corrupt an identifier, and a corrupted identifier produces a confident answer about the wrong train. PNRs are matched first so a 10-digit PNR is not partly read as a train number, and masked to the last four digits before anything is logged or prompted. **Two real bugs found in my own first implementation:** digit-bearing placeholders matched the numeric patterns they were meant to protect, and the non-alphanumeric collapse stripped the delimiters, so restoration failed and identifiers were lost; normalization now happens first with entities restored afterwards. A third finding: `\b[A-Z]{2,6}\b` matched the word "PNR" itself and any word a passenger typed in caps, so an explicit non-code word list was added. `VoiceIntakeService` checks size, duration and consent **before** the provider is called (an unbounded clip costs real money to transcribe), requires confirmation below a confidence threshold (a mis-heard train number is worse than asking), and falls back to text when no provider is configured rather than erroring. `DocumentExtractionService` marks every extraction `UNVERIFIED` until the passenger confirms it **and** it matches booking-service; a contradiction is `MISMATCH`, not verification, because the booking is the source of truth. Raw audio and documents are **not retained by default**. |
| T24 | `14` | **Verified** | Accessibility-aware journey assistance. `V13__accessibility_profiles.sql` adds `accessibility_profile` (every need nullable, consent + consent version) and `station_accessibility_attribute` (availability CHECK restricted to PRESENT/ABSENT). **`UNKNOWN` is deliberately not a stored value**: unknown is the *absence* of a row, which keeps "we have no data" from being confused with a recorded finding. `AccessibilityEvaluator` is deterministic Java, because which journeys suit a passenger with accessibility needs is not a judgement to delegate to a model. **The governing rule: missing data is `UNKNOWN`, never `PASS`** â€” a passenger who needs step-free access must not be told a route is suitable because nobody recorded whether the station has a lift; the absence of a finding is not a finding. An expired or future-dated record is treated as no data at all, not as a stale finding, so a lift removed two years ago does not still read as present. `UNKNOWN` is treated as a failure by the filter, so an unverified route is withheld rather than recommended; `FAIL` is reported over `UNKNOWN` when both occur because a verified absence is the more useful reason. A journey is only suitable if **every** station on it is. Needs are never inferred, and an unconsented profile applies nothing. The API is `/api/v1/me/accessibility` with **no user id in the path**, and deletion is a real delete â€” a retained row is a retained record of a disability. |
| T25 | `15` | **Verified** | Staff railway intelligence dashboard. `MetricCatalog` defines every metric that may appear (id, label, meaning, formula, owning team, unit, and a **freshness SLA**); a metric with no catalog entry is labelled `UNCATALOGUED` rather than shown as a normal figure, because an operator cannot act on a number whose meaning and owner are unknown. The SLA is the operationally important part: a "42 delayed trains" reading from six hours ago looks identical to a current one, so `StaffDashboardService` labels each metric `FRESH` or `STALE` against its own threshold and reports the age. RBAC is restricted to `ROLE_ADMIN`/`ROLE_OPERATOR`/`ROLE_ANALYST`, read from the authenticated `UserContext` and never from a request parameter â€” a role supplied by the client would be a permission the client grants itself. Reporting windows are **bounded to 90 days and clamped rather than rejected**, so a request for a year returns the last 90 days and says so, which prevents an unbounded scan while still being useful. `NarrativeClaimValidator` traces **every number in a generated narrative** back to the supplied snapshot: a model asked to review KPIs can produce a fluent paragraph containing a figure that appears nowhere in the data, and a confident number in an executive summary gets acted on. Ordinals and years are excluded so the check does not cry wolf. **A real hole found and fixed during testing:** the allowance for "87%" matching a `0.87` metric applied universally, so any figure exactly 100Ã— the truth validated â€” it now applies only to fraction-valued metrics. |
| T26 | `16` | **Verified (frontend)** | Frontend safety, freshness and privacy primitives, in the frontend repository. **The T26 defect was confirmed and fixed:** `clearSession` removed only four keys, leaving `railconnect_ai_chat_sessions_v1` (AI chat history, which can contain PNRs and journey details), `rc_booking_session` (trip data) and `railconnect_idem_*` (payment idempotency keys) behind â€” readable by the next person to use a shared device. New `utils/sessionCleanup.js` declares every user-data key in one place, clears them from both local and session storage, clears idempotency keys **by prefix** (one exists per booking, so the set cannot be enumerated), and states the deliberately preserved keys so their absence is a decision rather than an oversight. Cleanup is best-effort: a storage failure must not block sign-out. `utils/freshness.js` derives `LIVE`/`CACHED`/`STALE`/`UNKNOWN` with **per-domain thresholds** (seat availability changes in seconds, a timetable in days) and treats a missing or future timestamp as `UNKNOWN`, never as fresh â€” the same rule the backend applies to its own facts. `DataFreshnessBadge` renders the age with a word-based accessible name so freshness is not conveyed by colour alone. `DataStates.jsx` provides `Loading`/`Empty`/`Error`/`Unavailable`/`Partial`, kept distinct because they call for different user action; `Unavailable` deliberately offers no retry button. `api/envelope.js` adds typed envelope helpers that branch on `error.code` (never the message), preserve `correlationId`, and return `null` rather than the whole envelope when `data` is null. Frontend: **71 tests pass** (up from 29), `npm run build` succeeds, and the new files add **0 lint errors**. |
| T27 | `16` | **Verified (frontend)** | Passenger and staff feature views, in the frontend repository. Built as **five pure view models with 85 tests** rather than JSX, because the project's `node:test` runner has no JSX transform â€” pure logic can be genuinely tested, rendering cannot. `copilotViewModel` labels facts the backend reported as unavailable rather than omitting them ("no disruption" and "we could not check" call for different decisions), requires confirmation on a low-confidence transcript (a mis-heard train number produces a confident answer about the wrong train), and marks an OCR extraction `UNVERIFIED` until confirmed. `timelineViewModel` never presents an ESTIMATED time as ACTUAL, gives milestones a stable tie-break so the order cannot change between renders, and stops polling once a journey is terminal. `alternativesViewModel` marks an expired quote as **not bookable** while still showing it, preserves the backend's deterministic rank rather than re-sorting, and reports `bookingModified: false` as a fact the UI can rely on â€” a passenger who believes their booking was changed when it was not will miss their train. `accessibilityViewModel` maps any unrecognised outcome to `UNKNOWN`, never `PASS` (failing open is how a bug strands a passenger), renders each outcome with a **word** rather than colour alone, and keeps unstated needs `null` rather than `false`. `dashboardViewModel` keeps a stale metric's card but marks it, withholds a narrative citing unsupplied figures entirely rather than showing it with a caveat, and states when a reporting window was clamped. |
| T28 | `10` | **Verified** | Kill switches, latency budgets and documentation sync. **The first requirement was not actually met and is now fixed:** there was no `LLM` master switch, only per-provider and per-feature flags, so an operator facing a provider-wide incident had to disable every feature individually and would miss any added since. `AiProperties.enabled` is added as the single lever, wired into `AiChatService`'s two provider-availability chokepoints, declared in `application.yml` and `.env.example` â€” and it deliberately does **not** gate deterministic logic, which must keep working when the model is unavailable. `KillSwitchTest` (16 tests) verifies each switch is individually disableable and **independent**: disabling RAG does not disable the concierge, disabling delivery does not stop tracking (an operator must be able to stop sending without losing the activity record), and disabling the cache leaves RAG working, since an optimisation failure must not become an outage. `InsightLatencyBenchmarkTest` (9 budgets) covers ranking, narrative validation, hashing, cache keying, citation validation, impact assessment, timeline ordering and metric views â€” all deterministic paths. **The first budgets did not bite:** set by intuition they were 10-100x looser than actual, and a deliberately injected O(n^2) regression passed. After **measuring real latencies** the budgets were set to roughly 3x measured, and the suite now catches a 4.02 ms regression against a 0.15 ms budget (26x over) with a precise message. |
