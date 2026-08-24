# Insight Service - Spring AI 2.0 Architecture

This document describes the **current** AI architecture of `insight-service` after the
Spring AI 2.0 refactor. It supersedes any prior design notes.

```
Controller -> Application Service -> AiChatService (ChatClient)
                                          |
                    ---------------------+---------------------
                    |            |               |
                Advisors        Tools           RAG
           (Memory/Cache)  (RailConnect APIs) (Qdrant)
                    |            |               |
                    ---------------------+---------------------
                                          |
                                      ChatModel
                                    /          \
                              GoogleGenAiChatModel   OpenAiChatModel
                                (Gemini)                (OpenAI)
```

## Provider selection

Configured under `railconnect.ai.providers.*` (see `AiProperties`):

| OpenAI | Gemini | Active provider |
|---|---|---|
| enabled | enabled | **Gemini** (`gemini-3.5-flash`, configurable) |
| enabled | disabled | OpenAI |
| disabled | enabled | Gemini |
| disabled | disabled | none - AI endpoints fail gracefully (`AiUnavailableException`), business services fall back to a clearly-labelled rule-based estimate |

Both `OpenAiChatModel` and `GoogleGenAiChatModel` are Spring Boot auto-configured
(`spring-ai-starter-model-openai`, `spring-ai-starter-model-google-genai`) - no manual HTTP
calls to either provider exist anywhere in this service. `AiChatService` is the only class
that implements the (business, not protocol-level) provider-precedence rule above, and it
retries with the other enabled provider if the primary throws at call time.

## ChatClient composition (`AiChatService`)

* **Conversational client** (AI Concierge): `SimpleLoggerAdvisor` + `MessageChatMemoryAdvisor`
  (JDBC-backed, bounded to the last 20 messages) + `QuestionAnswerAdvisor` (RAG, if enabled) +
  `SemanticCacheAdvisor` (Redis, if enabled) + `RailwayTools` (tool calling).
* **Structured client** (predictions/insights/recommendations): `SimpleLoggerAdvisor` only - no
  memory or caching, since this data is dynamic/user-specific and must never be served stale
  from a semantic cache (per RailConnect caching policy).

## Structured output

`AiChatService.generateStructured(system, user, Class)` uses Spring AI's native
`.entity(Class)` structured-output conversion. Every result is passed through
`AiOutputValidator`, which runs Jakarta Bean Validation on the record
(`RecommendationResponse`/`TrainRecommendation`, `DelayPrediction`, `PricingInsight`,
`OperationalInsight` in `dto.ai`) - delay minutes >= 0, scores in `[0,1]`, risk/demand
restricted to a fixed enum-like set of strings. Invalid or missing output is treated exactly
like a provider failure.

## Tool calling

`RailwayTools` exposes four read-only `@Tool` methods to the Concierge `ChatClient`:
`searchTrainSchedules`, `checkSeatAvailability`, `checkPnrStatus`, `getStationDetails`. Each
calls the real `train-catalog-service`/`booking-service` REST APIs via `CatalogServiceClient`/
`BookingServiceClient` (plain `RestClient`, since these are internal microservice calls, not
LLM provider calls). `ToolInvocationTracker` records which tools the model actually invoked so
`/api/v1/ai/chat` responses report genuine tool usage instead of a keyword guess.

## RAG

`spring-ai-starter-vector-store-qdrant` auto-configures the `VectorStore` bean from
`spring.ai.vectorstore.qdrant.*` properties (collection `insight_memory`). On startup,
`KnowledgeBaseIngestionService` idempotently ingests the markdown files under
`src/main/resources/knowledge/` (cancellation/refund policy, station facilities, operations
glossary) as the retrieval corpus for the Concierge's `QuestionAnswerAdvisor`
(top-K 4, similarity threshold 0.72, to keep retrieval focused and token usage low).

## Chat memory

`spring-ai-starter-model-chat-memory-repository-jdbc` persists conversation working-memory in
Postgres (survives restarts, unlike the previous in-memory implementation), bounded to the last
20 messages per conversation via `MessageWindowChatMemory`. The full conversation history is
still recorded separately in the `chat_conversations`/`chat_messages` tables for the
`/api/v1/ai/conversations` APIs.

## Semantic cache

`spring-ai-redis-semantic-cache` + its autoconfiguration cache informational Concierge replies
in Redis (similarity threshold 0.92, `insight:semantic-cache:` prefix). It is only attached to
the conversational client - predictions/recommendations are never cached, since they depend on
live inventory/delay data.

## Real-time grounding

* `OperationalEventConsumer` (`@KafkaListener`) consumes `simulation.train.state`,
  `simulation.delay.event`, `inventory.events`, and `booking.events`, updating
  `OperationalSignalService` (an in-memory latest-signal cache) so delay predictions are
  grounded in the live simulation state rather than invented.
* `InfluxTelemetryQueryService` reads aggregated (never raw) historical delay telemetry that
  `simulation-service` writes, to add historical context to delay predictions.
* `CatalogServiceClient` supplies real train/availability candidates to the recommendation and
  pricing prompts.

## Feature flags

All under `railconnect.ai.features.*` (`AiProperties.Features`): `recommendationsEnabled`,
`conciergeEnabled`, `operationalInsightsEnabled`, `predictionsEnabled`, `ragEnabled`,
`semanticCacheEnabled`. Checked in the relevant application service only - no scattered
`if` checks across unrelated classes.

## Observability

Spring AI 2.0's built-in observability (Micrometer spans for chat/tool/advisor calls) is
active by default alongside the existing `micrometer-registry-prometheus` + actuator
`/actuator/prometheus` endpoint. No prompts or API keys are logged (`SimpleLoggerAdvisor` logs
request/response metadata, not secrets).

## Real-time, event-driven recommendations & suggestions

Proactive (not user-requested) recommendations/suggestions - "insight-service watches real
platform activity and reacts" - are a separate, dedicated module: **`engagement/`**. See
**`ENGAGEMENT_ARCHITECTURE.md`** for the full design (activity ingestion, trigger rule engine,
deterministic ranking, frequency capping, delivery, feedback loop). Notably, AI plays a much
smaller, optional role there than in the rest of this document: ranking is deterministic by
design, and AI (when enabled) only ever phrases the message text for a small number of triggers
- it never chooses which candidate wins.

## What was removed

`AiProviderRouter`, `FallbackChatModel` (a hand-written mock LLM that pattern-matched prompts
and returned canned JSON), and `AiToolRegistry` (mock tools that were never actually wired into
tool-calling) have been deleted. Their responsibilities are now covered by `AiChatService`,
real `@Tool`-annotated `RailwayTools`, and clearly-labelled rule-based fallbacks inside each
business service (only used when AI is genuinely unavailable).

## Local development without external AI infra

Tests run against H2 + Flyway disabled + Qdrant schema-init disabled
(`src/test/resources/application-test.yml`) and both AI providers disabled, so
`mvn test` requires no network access, API keys, or running Qdrant/Redis/Kafka/Postgres.
For a full local run with real AI/RAG/cache, start `docker compose up -d` (Postgres, Kafka,
Redis, Qdrant, InfluxDB) and provide `OPENAI_API_KEY` and/or `GEMINI_API_KEY` in `.env`.
