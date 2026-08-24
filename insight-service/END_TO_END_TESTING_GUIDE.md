# Insight Service - End-to-End Testing Guide

This walks through verifying **every** feature of the refactored `insight-service`: automated
tests, REST endpoints, RAG, tool calling, semantic cache, provider failover, and the full
real-time event -> AI -> WebSocket pipeline. Commands are PowerShell (Windows), with a `curl`
alternative noted where useful. Replace `localhost:4007` if you change the port.

---

## 0. Prerequisites

1. **Infra** (from `backend/`):
   ```powershell
   docker compose up -d postgres kafka redis qdrant influxdb
   ```
   (uncomment those services in `docker-compose.yaml` first if they're still commented out).
2. **Database**: `railconnect_insights` must exist (created by `docker/pgsql/init.sql`) - Flyway
   applies `V1__init_insight_schema.sql` and `V2__add_proactive_insights.sql` automatically on
   startup.
3. **.env** (in `backend/` or `backend/insight-service/`) with at least:
   ```
   DB_PASSWORD=postgres
   OPENAI_ENABLED=true
   OPENAI_API_KEY=sk-...
   GEMINI_ENABLED=true
   GEMINI_API_KEY=...
   ```
   Leave both AI keys unset/blank to specifically test "graceful failure" behaviour (section 7).
4. **Sibling services** for tool-calling/grounding to return real (not "unavailable") data:
   `train-catalog-service` (4002) and `booking-service` (4003) should also be running. Every AI
   feature still works without them, just with the graceful "data unavailable" text you'll see
   in a few places below.
5. **Run the service**:
   ```powershell
   mvn -f "backend\insight-service\pom.xml" spring-boot:run
   ```
   Watch the startup log for:
   - `Ingested 3 railway knowledge documents into the Qdrant vector store.` (RAG seeded)
   - No `APPLICATION FAILED TO START` (if it fails, see Troubleshooting).

---

## 1. Automated test suite (fastest sanity check)

```powershell
mvn -f "backend\insight-service\pom.xml" clean test
```
Expect `Tests run: 22, Failures: 0, Errors: 0` (no live infra/API keys required - the test
profile runs against H2 and disables both AI providers/RAG/cache). This covers:
- `AiChatServiceTest` - all 4 provider-flag combinations + primary-failure fallback.
- `InsightServiceTest` - concierge/recommendation/delay/pricing service logic incl. AI-unavailable fallbacks.
- `InsightControllerTest` - every REST endpoint including the new insight feed.
- `InsightEventProducerTest` - Kafka publishing.
- `InsightServiceApplicationTests` - full Spring context boots.

---

## 2. Health & provider status

```powershell
curl http://localhost:4007/actuator/health
curl http://localhost:4007/api/v1/ai/providers/status
```
Expected `data`: `activeProvider` = `GEMINI` if both keys are set (business rule: Gemini wins),
`OPENAI` if only OpenAI is set, `NONE` if neither is set. `details.rag`/`details.semanticCache`
reflect the feature flags.

---

## 3. AI Concierge (chat, tool calling, memory, RAG)

### 3.1 Basic chat + real tool calling
```powershell
curl -X POST http://localhost:4007/api/v1/ai/chat `
  -H "X-User-Id: user-1" -H "Content-Type: application/json" `
  -d '{"message":"What trains run from NDLS to MMCT?"}'
```
Check the response's `toolsExecuted` array - it should contain `searchTrainSchedules` **only if
the model actually chose to call it** (this is genuine tool invocation via `RailwayTools`, not a
keyword guess). If `train-catalog-service` isn't running you'll see a graceful "no live schedule
data" sentence inside the reply rather than an error.

### 3.2 Conversation memory
Send a second message reusing the returned `conversationId`:
```powershell
curl -X POST http://localhost:4007/api/v1/ai/chat `
  -H "X-User-Id: user-1" -H "Content-Type: application/json" `
  -d '{"conversationId":"<id-from-previous-response>","message":"What class did I just ask about?"}'
```
The model should reference the earlier turn. Verify persistence:
```sql
select * from chat_conversations where user_id='user-1';
select * from chat_messages order by created_at desc limit 5;
```
Also check the Spring-AI-managed JDBC chat memory table (auto-created):
```sql
select * from spring_ai_chat_memory order by "timestamp" desc limit 5;
```

### 3.3 RAG (knowledge base grounding)
```powershell
curl -X POST http://localhost:4007/api/v1/ai/chat `
  -H "X-User-Id: user-2" -H "Content-Type: application/json" `
  -d '{"message":"What is the cancellation fee if I cancel 2 days before departure?"}'
```
The answer should match `src/main/resources/knowledge/cancellation-refund-policy.md` (25%
charge). To prove retrieval is actually happening, temporarily stop Qdrant and repeat the
request - the answer should become vaguer/generic (no grounding), and the log should show
`RAG enabled but no VectorStore bean is available` was **not** printed at startup, but requests
will fail advisor lookup gracefully back to the plain LLM answer.

Verify the collection was seeded:
```powershell
curl http://localhost:6333/collections/insight_memory
```

### 3.4 Semantic cache
Ask the **same** informational question twice in a row (different conversation ids are fine -
the cache is keyed by semantic similarity of the message, not the conversation):
```powershell
curl -X POST http://localhost:4007/api/v1/ai/chat -H "X-User-Id: user-3" -H "Content-Type: application/json" -d '{"message":"What facilities does New Delhi station have?"}'
curl -X POST http://localhost:4007/api/v1/ai/chat -H "X-User-Id: user-3" -H "Content-Type: application/json" -d '{"message":"Tell me about the facilities at New Delhi railway station"}'
```
The second call should be noticeably faster (served from Redis, no LLM round-trip). Confirm keys exist:
```powershell
docker exec -it railconnect-redis redis-cli KEYS "insight:semantic-cache:*"
```

---

## 4. Predictions & recommendations (pull-based)

```powershell
# Delay prediction
curl "http://localhost:4007/api/v1/ai/predict/delay?trainNumber=12951&origin=NDLS&destination=MMCT"

# Pricing prediction
curl -X POST http://localhost:4007/api/v1/ai/predict/price -H "Content-Type: application/json" `
  -d '{"trainId":"train-1","trainNumber":"12951","origin":"NDLS","destination":"MMCT","travelClass":"3A","baseFare":1500}'

# Recommendations (generate + fetch)
curl -X POST "http://localhost:4007/api/v1/ai/recommendations/generate?origin=NDLS&destination=MMCT&travelClass=3A" -H "X-User-Id: user-1"
curl http://localhost:4007/api/v1/ai/recommendations -H "X-User-Id: user-1"
```
All three validate the structured AI output (`DelayPrediction`/`PricingInsight`/
`RecommendationResponse`) before returning it - risk levels are always one of
`LOW|MEDIUM|HIGH|CRITICAL`, scores always `0.0-1.0`. Check the `insight.events` Kafka topic for
the `DELAY_ALERT`/`SURGE_PRICE_ALERT`/`RECOMMENDATION` events these calls emit:
```powershell
docker exec -it railconnect-kafka kafka-console-consumer --bootstrap-server localhost:9092 --topic insight.events --from-beginning
```

## 5. Operational insights (role-protected)

```powershell
curl http://localhost:4007/api/v1/ai/analytics/dashboard -H "X-User-Roles: ROLE_ANALYST" -H "X-User-Id: analyst-1"
curl http://localhost:4007/api/v1/ai/analytics/insights -H "X-User-Roles: ROLE_ANALYST" -H "X-User-Id: analyst-1"
```
Without `X-User-Roles` containing `ROLE_ADMIN`/`ROLE_OPERATOR`/`ROLE_ANALYST` you should get a
403/401 from `railconnect-common`'s `SecurityAuthorizationAspect`.

---

## 6. The User Activity Tracking & Recommendation Trigger Engine (`engagement/` module)

This is the "insight-service watches what you do on the platform and pushes you something
without you asking" flow - see `ENGAGEMENT_ARCHITECTURE.md` for the full design. Delivery for
in-app recommendations goes through the **existing, unmodified** `notification-service`
(`NotificationKafkaConsumer.handleInsightEvents` -> `/user/queue/insights` or
`/topic/insights`) - insight-service does not run its own WebSocket server.

### 6.1 Connect a WebSocket client (via notification-service, not insight-service)
```js
// against notification-service, e.g. http://localhost:4005/ws (check its actual endpoint path)
const socket = new SockJS(`${NOTIFICATION_SERVICE_URL}/ws`);
const client = Stomp.over(socket);
client.connect({}, () => {
  client.subscribe('/user/queue/insights', frame => console.log('insight', JSON.parse(frame.body)));
  client.subscribe('/topic/insights', frame => console.log('broadcast insight', JSON.parse(frame.body)));
});
```

### 6.2 Automated proof: run the flagship end-to-end test
```powershell
mvn -f "backend\insight-service\pom.xml" test -Dtest=EngagementDelayScenarioIntegrationTest
```
This spins up embedded Kafka + a real Testcontainers Redis, publishes a real `BookingConfirmed`
then a real `TrainDelayed`-shaped event, and asserts the resulting `APPROVED`, `DELAY_IMPACT`
`recommendations` row - the full pipeline, no mocks. (Requires Docker running, for the Redis
container only.)

### 6.3 Manual trigger: delay alert to affected passengers
First get a real booking indexed (either drive `booking-service` for real, or publish directly):
```powershell
$body = @'
{"eventId":"11111111-1111-1111-1111-111111111111","eventType":"BookingConfirmed","eventVersion":"1.0","occurredAt":"2026-08-24T10:00:00Z","correlationId":"test-1","source":"booking-service","payload":{"pnr":"1234567890","userId":"user-42","trainNumber":"12951"}}
'@
$body | docker exec -i railconnect-kafka kafka-console-producer --bootstrap-server localhost:9092 --topic booking.events --property "parse.key=false"
```
Then publish a delay event as `simulation-service` would (raw JSON, no envelope - the real topic
is `simulation.delay.event`, not the illustrative `train.delay.events` name):
```powershell
$body = '{"trainNumber":"12951","trainOperationId":"op-1","delayMinutes":25}'
$body | docker exec -i railconnect-kafka kafka-console-producer --bootstrap-server localhost:9092 --topic simulation.delay.event --property "parse.key=false"
```
Verify:
1. `select * from trigger_firings where trigger_type='DELAY_IMPACT' order by fired_at desc limit 1;`
2. `select * from recommendations where user_id='user-42' order by created_at desc limit 1;` -> `status=APPROVED`
3. A matching event on `insight.events`:
   ```powershell
   docker exec -it railconnect-kafka kafka-console-consumer --bootstrap-server localhost:9092 --topic insight.events --from-beginning
   ```
4. `curl "http://localhost:4007/api/v1/recommendations/me" -H "X-User-Id: user-42"` returns it (paginated, `PageResponse`).
5. Delays under 20 minutes (`ENGAGEMENT_DELAY_THRESHOLD_MINUTES`) should **not** produce a recommendation - verify with `delayMinutes: 5`.

### 6.4 Frequency capping and duplicate suppression
Repeat 6.3's delay publish immediately (same user, same category, same candidate type) - the
second `recommendations` row should have `status=SUPPRESSED`, `suppression_reason=DUPLICATE`
(within the dedup window) - `DELAY_IMPACT` is TIME_SENSITIVE so it is never frequency-capped, but
`ABANDONED_SEAT_HOLD`/`POST_CANCELLATION_REBOOK` are (1/day) - trigger one twice for the same
user within 24h and confirm the second is `SUPPRESSED`, `FREQUENCY_CAPPED`.

### 6.5 Feedback loop
```powershell
$recId = "<id from the recommendations row above>"
curl -X POST "http://localhost:4007/api/v1/recommendations/$recId/impression" -H "X-User-Id: user-42"
curl -X POST "http://localhost:4007/api/v1/recommendations/$recId/click" -H "X-User-Id: user-42"
curl "http://localhost:4007/api/v1/recommendations/$recId/explanation" -H "X-User-Id: user-42"
```
The explanation response includes the trigger's match context and the score breakdown per
ranking strategy - this is the "why am I seeing this" support-debug view (11).

---

## 7. Provider selection & graceful failure

| Scenario | How to test | Expected |
|---|---|---|
| Both enabled | default `.env` | `/providers/status` -> `GEMINI` |
| Only OpenAI | set `GEMINI_ENABLED=false`, restart | -> `OPENAI` |
| Only Gemini | set `OPENAI_ENABLED=false`, restart | -> `GEMINI` |
| Neither | set both `_ENABLED=false`, restart | -> `NONE`; `/chat` returns the "temporarily unavailable" message (HTTP 200, not 500); `/predict/delay` and `/predict/price` return clearly-labelled rule-based estimates (`explanation`/`recommendation` text says "Rule-based estimate...") |
| Primary fails at call time | temporarily point `spring.ai.openai.api-key` at an invalid value while Gemini is valid, or vice versa | `AiChatService` logs a fallback warning and the *other* provider answers transparently |

All of the above (including the exact failover behaviour) are also covered without any network
calls in `AiChatServiceTest` - re-run just that class for a fast confidence check:
```powershell
mvn -f "backend\insight-service\pom.xml" test -Dtest=AiChatServiceTest
```

---

## 8. Feature flags

Toggle any of `AI_RECOMMENDATIONS_ENABLED`, `AI_CONCIERGE_ENABLED`,
`AI_OPERATIONAL_INSIGHTS_ENABLED`, `AI_PREDICTIONS_ENABLED`, `AI_RAG_ENABLED`,
`AI_SEMANTIC_CACHE_ENABLED` to `false` and restart:
- `AI_CONCIERGE_ENABLED=false` -> `/chat` replies "The AI Concierge feature is currently disabled."
- `AI_RECOMMENDATIONS_ENABLED=false` -> recommendations fall back to catalog-duration ranking (no LLM call), and real-time booking-triggered suggestions fall back to the templated "Booking confirmed!" message.
- `AI_PREDICTIONS_ENABLED=false` -> delay/pricing use rule-based estimates only.
- `AI_RAG_ENABLED=false` -> `QuestionAnswerAdvisor` is never attached; policy questions get a plain (ungrounded) LLM answer.
- `AI_SEMANTIC_CACHE_ENABLED=false` -> repeated identical questions always hit the LLM again.

---

## 9. Observability

```powershell
curl http://localhost:4007/actuator/prometheus | Select-String "spring_ai"
```
Look for Spring AI's built-in Micrometer metrics (`spring.ai.chat.client`, tool call spans,
etc.) alongside the existing `http_server_requests` metrics - all without any prompts or API
keys appearing in the output.

---

## 10. Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| `APPLICATION FAILED TO START` mentioning `googleGenAiClient`/`Incomplete Google GenAI configuration` | `GEMINI_API_KEY` env var got fully unset (not even the placeholder default resolved) - check your `.env` is actually being loaded (`spring.config.import` looks for `../.env`/`.env` relative to the working directory you launched `mvn` from). |
| `APPLICATION FAILED TO START` mentioning Qdrant `UNAVAILABLE` | Qdrant isn't running/reachable, and `spring.ai.vectorstore.qdrant.initialize-schema=true` tries to create the collection eagerly. Start Qdrant, or temporarily set `AI_RAG_ENABLED=false` **and** `spring.ai.vectorstore.qdrant.initialize-schema=false` if you want to run without it. |
| `/chat` always says "temporarily unavailable" even with keys set | Check `/providers/status` - if `activeProvider` is `NONE`, your `railconnect.ai.providers.*.enabled` flags are false, not the Spring AI-level key. |
| WebSocket connects but never receives anything | Confirm the STOMP `SUBSCRIBE` frame's `destination` is exactly `/user/queue/insights` (the `/user` prefix is required - it's what lets Spring route to the right principal) and that your `userId` query param matches the `X-User-Id`/`userId` used when publishing the triggering event. |
| Kafka consumer never fires | Check the consumer group `insight-service-group` isn't stuck rebalancing/behind (`kafka-consumer-groups --describe --group insight-service-group --bootstrap-server localhost:9092`), and that your test JSON's `payload` field names exactly match what `OperationalEventConsumer` reads (`userId`, `trainId`, `trainNumber`, `holdReference`, `holdDurationSeconds`, etc.). |
