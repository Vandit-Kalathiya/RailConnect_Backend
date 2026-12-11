# RailConnect AI Insight Service: Complete Status, Architecture & Capabilities Catalogue

**Service Name**: `insight-service`  
**Base Directory**: [`insight-service/`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service)  
**Port**: `4007` (Default) | Injected via `${INSIGHT_SERVICE_PORT:${SERVER_PORT:4007}}`  
**Database**: PostgreSQL 16 (`railconnect_insights`)  
**Gateway Routes**: `/api/v1/ai/**`, `/api/v1/recommendations/**`  
**Runtime**: Java 25 | Framework: Spring Boot 4.1.0 | AI Framework: Spring AI 2.0.1  
**Document Generated**: October 2026  

---

## 1. Executive Summary & Current Operational Status

### 1.1 Current Health & Verification Status
* **Compilation Status**: **SUCCESS**. All 119 source files compile cleanly with Java 25 `javac` and Spring Boot 4.1.0 without errors.
* **Test Suite Status**: **100% PASSING (44/44 Tests Pass, 0 Failures, 0 Errors, 0 Skipped)**.
  * Unit tests for AI provider failover, output validation, and prompt generation: **PASS**
  * MockMvc tests for `InsightController` and `EngagementController`: **PASS**
  * Unit tests for each of the 5 engagement triggers and candidate generators: **PASS**
  * Deterministic ranking strategy tests: **PASS**
  * Kafka producer & serialization tests: **PASS**
  * True End-to-End Pipeline Integration Test (`EngagementDelayScenarioIntegrationTest`) with embedded Kafka and Testcontainers Redis: **PASS**
* **Architectural State**: Modernized to **Spring AI 2.0.1 ChatClient and Advisor architecture**, replacing legacy mock routers and ad-hoc HTTP calls with Spring AI autoconfigured clients, JDBC chat memory, Qdrant RAG, and Redis semantic caching.

---

## 2. High-Level Architecture

The `insight-service` encompasses two major architectural pillars:
1. **Interactive AI Intelligence & Analytics Subsystem** (`ai/`, `service/`, `controller/`): On-demand conversational assistance, dynamic pricing prediction, delay risk forecasting, personalized route discovery, and executive network intelligence.
2. **Autonomous Proactive Engagement & Trigger Subsystem** (`engagement/`): An asynchronous, event-driven pipeline that watches live platform telemetry (delays, waitlist promotions, seat releases, cancellations), aggregates user context into a Redis feature store, evaluates rules, deterministically scores candidates, enforces frequency caps, and delivers recommendations via Kafka to `notification-service`.

```mermaid
flowchart TD
    subgraph ClientAndGateway ["Client & API Gateway (Port 4000)"]
        Client["Web / Mobile Frontend"]
        Gateway["API Gateway"]
        Client --> Gateway
    end

    subgraph InsightService ["insight-service (Port 4007)"]
        subgraph RESTControllers ["REST Controllers"]
            IC["InsightController (/api/v1/ai/**)"]
            EC["EngagementController (/api/v1/recommendations/**)"]
        end

        subgraph CoreServices ["Core Business Services"]
            ConciergeSvc["AiConciergeService"]
            PricingSvc["PricingPredictionService"]
            DelaySvc["DelayPredictionService"]
            RecSvc["RecommendationService"]
            AnalyticsSvc["AnalyticsService"]
            FeedSvc["EngagementFeedService"]
        end

        subgraph SpringAIPipeline ["Spring AI 2.0 ChatClient Pipeline"]
            AiChatSvc["AiChatService (Provider Failover)"]
            ChatClient["ChatClient"]
            LoggerAdv["SimpleLoggerAdvisor"]
            MemoryAdv["MessageChatMemoryAdvisor (JDBC)"]
            RAGAdv["QuestionAnswerAdvisor (Qdrant)"]
            CacheAdv["SemanticCacheAdvisor (Redis)"]
            Tools["RailwayTools (@Tool: Catalog & Booking)"]
            AiChatSvc --> ChatClient
            ChatClient --> LoggerAdv
            ChatClient --> MemoryAdv
            ChatClient --> RAGAdv
            ChatClient --> CacheAdv
            ChatClient --> Tools
        end

        subgraph EngagementModule ["Proactive Engagement Engine (engagement/)"]
            KListener["ActivityEventListener"]
            Normalizer["DomainEventNormalizer"]
            Aggregator["ActivityAggregator (Redis Feature Store)"]
            TriggerEngine["RecommendationTriggerEngine (5 Triggers)"]
            RecEngine["RecommendationEngine (Deterministic Ranking)"]
            DeliveryGate["DeliveryGate (Preferences & Frequency Caps)"]
            KListener --> Normalizer --> Aggregator --> TriggerEngine --> RecEngine --> DeliveryGate
        end

        subgraph EventBridge ["Kafka & Telemetry Bridge"]
            EventPub["InsightEventProducer"]
            SignalSvc["OperationalSignalService (Live Signal Cache)"]
            InfluxQuery["InfluxTelemetryQueryService"]
        end
    end

    subgraph ExternalInfra ["Backing Infrastructure & External Services"]
        Postgres[("PostgreSQL: railconnect_insights")]
        RedisStore[("Redis: Activity, Caps & Semantic Cache")]
        QdrantStore[("Qdrant: Vector Store / RAG")]
        InfluxDBStore[("InfluxDB: Historical Telemetry")]
        KafkaCluster{{"Kafka Cluster"}}
        CatalogSvc["train-catalog-service (4002)"]
        BookingSvc["booking-service (4003)"]
        UserSvc["user-service (4001)"]
        NotifySvc["notification-service (4005)"]
        LLMProviders["Google Gemini / OpenAI"]
    end

    Gateway --> IC
    Gateway --> EC
    IC --> ConciergeSvc & PricingSvc & DelaySvc & RecSvc & AnalyticsSvc
    EC --> FeedSvc

    ConciergeSvc --> AiChatSvc
    PricingSvc --> AiChatSvc
    DelaySvc --> AiChatSvc
    RecSvc --> AiChatSvc
    AnalyticsSvc --> AiChatSvc

    AiChatSvc --> LLMProviders
    Tools --> CatalogSvc & BookingSvc
    RAGAdv --> QdrantStore
    MemoryAdv --> Postgres
    CacheAdv --> RedisStore

    KafkaCluster --> KListener
    KListener --> SignalSvc
    DeliveryGate --> EventPub
    EventPub --> KafkaCluster
    KafkaCluster --> NotifySvc

    DelaySvc --> InfluxQuery
    InfluxQuery --> InfluxDBStore
    PricingSvc & RecSvc --> CatalogSvc
    DeliveryGate --> UserSvc
    Aggregator --> RedisStore
    CoreServices --> Postgres
    EngagementModule --> Postgres
```

---

## 3. Spring AI 2.0 Architecture & LLM Orchestration

### 3.1 Dual Provider Support & Failover Policy
The service integrates with **OpenAI** and **Google Gemini** using native Spring AI starters (`spring-ai-starter-model-openai`, `spring-ai-starter-model-google-genai`). Provider selection is configured in `railconnect.ai.providers.*` and executed centrally in [`AiChatService`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/ai/AiChatService.java):

| Provider Configuration | Active Primary | Fallback Behavior |
| :--- | :--- | :--- |
| **Both OpenAI & Gemini enabled** | **Google Gemini** (`gemini-3.5-flash`) | Automatic runtime failover to **OpenAI** (`gpt-4o-mini`) on call exception |
| **Only Gemini enabled** | **Google Gemini** | Graceful degradation if Gemini fails |
| **Only OpenAI enabled** | **OpenAI** | Graceful degradation if OpenAI fails |
| **Both disabled / unconfigured** | **None** | Throws `AiUnavailableException`; business services seamlessly fall back to deterministic, clearly-labelled rule-based estimates |

### 3.2 ChatClient Specialization
* **Conversational Client (AI Concierge)**:
  * `SimpleLoggerAdvisor`: Logs request/response tokens and timing without exposing secrets or prompts.
  * `MessageChatMemoryAdvisor`: Persists dialogue turns into PostgreSQL via Spring AI JDBC Chat Memory, maintaining a sliding window of the last **20 messages**.
  * `QuestionAnswerAdvisor` (RAG): Queries Qdrant vector store (`topK = 4`, `similarityThreshold = 0.72`) for official railway rules and station guides.
  * `SemanticCacheAdvisor`: Queries Redis (`index-name: insight-semantic-cache`, similarity threshold `0.92`) to instantaneously return identical informational inquiries without re-prompting the LLM.
  * `RailwayTools`: Exposes read-only domain operations for real-time schedule, station, inventory, and PNR resolution.
* **Structured Client (Predictions, Insights, Recommendations)**:
  * Uses `SimpleLoggerAdvisor` only.
  * **Zero memory and zero semantic cache**: Ensures dynamic pricing, operational delays, and passenger recommendations are never served stale.
  * Uses Spring AI `.entity(Class)` structured extraction.
  * Validated through `AiOutputValidator` using Jakarta Bean Validation constraints.

---

## 4. Complete Feature & Functional Catalogue

### Feature 1: AI Concierge & Conversational Assistant
* **Implementation**: [`AiConciergeServiceImpl.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/service/AiConciergeServiceImpl.java)
* **Description**: Natural language interactive assistant capable of answering complex travel inquiries, searching train schedules, querying station facilities, checking seat availability, and tracking PNR states.
* **Key Capabilities**:
  * Persistent conversation tracking: Conversations and turns are stored in `chat_conversations` and `chat_messages` tables.
  * Multi-turn context preservation via Spring AI JDBC Chat Memory (`spring_ai_chat_memory`).
  * Genuine Tool Invocation Tracking: Uses [`ToolInvocationTracker`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/ai/tools/ToolInvocationTracker.java) to inspect actual tools executed during the prompt and return them in the response payload.
  * Graceful fallback when AI is unavailable with friendly offline guidance.

### Feature 2: Railway Domain Tools for LLMs
* **Implementation**: [`RailwayTools.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/ai/tools/RailwayTools.java)
* **Description**: Provides read-only tools annotated with `@Tool` for LLM function calling, backed by internal REST clients (`CatalogServiceClient`, `BookingServiceClient`):
  1. `searchTrainSchedules(origin, destination, travelDate)`: Queries real schedules between stations.
  2. `checkSeatAvailability(trainId, travelDate, travelClass)`: Queries live inventory counts (Confirmed, RAC, Waitlist).
  3. `checkPnrStatus(pnr)`: Queries live passenger booking status, travel dates, and fares.
  4. `getStationDetails(stationCode)`: Queries station name, city, and railway zone.

### Feature 3: Dynamic Pricing & Fare Surge Forecasting
* **Implementation**: [`PricingPredictionServiceImpl.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/service/PricingPredictionServiceImpl.java)
* **Description**: Generates dynamic fare predictions and demand classifications based on base fare, booking window, days until departure, and live inventory status.
* **Key Capabilities**:
  * Live Inventory Grounding: Injects real available seat, RAC, and waitlist counts into the prompt context.
  * Structured output extraction (`PricingInsight`: surge multiplier `0.5 - 3.0`, demand level `LOW/MEDIUM/HIGH/PEAK`, operational recommendation).
  * Automated Alert Emission: When predicted surge multiplier $\ge 1.25\times$, publishes `SURGE_PRICE_ALERT` event to Kafka topic `insight.events`.
  * Rule-Based Fallback: In the absence of AI, applies booking velocity heuristics based on departure timeline ($<1$ day: 1.4x PEAK, $\le 3$ days: 1.25x HIGH, $\le 7$ days: 1.1x MEDIUM, $>7$ days: 1.0x LOW).

### Feature 4: Section Delay & Congestion Prediction
* **Implementation**: [`DelayPredictionServiceImpl.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/service/DelayPredictionServiceImpl.java)
* **Description**: Forecasts estimated arrival delays and section congestion risk for a specific train corridor.
* **Key Capabilities**:
  * Real-Time Stream Grounding: Inspects [`OperationalSignalService`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/event/consumer/OperationalSignalService.java) for live delay minutes observed from `simulation.delay.event` and `simulation.train.state`.
  * Historical Telemetry Grounding: Queries [`InfluxTelemetryQueryService`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/telemetry/InfluxTelemetryQueryService.java) for 24-hour mean historical delay trends recorded by `simulation-service`.
  * Structured output extraction (`DelayPrediction`: estimated delay in minutes, risk level `LOW/MEDIUM/HIGH/CRITICAL`, on-time probability `0.0 - 1.0`, rationale).
  * Automated Event Broadcast: Publishes `DELAY_ALERT` event to Kafka topic `insight.events`.
  * Rule-Based Fallback: Extrapolates from latest live simulation signal or applies train priority tier rules (Tier-1 trains: 12xxx/22xxx/20xxx estimated at 5 mins, standard trains at 20 mins).

### Feature 5: Personalized Travel Route Recommendations
* **Implementation**: [`RecommendationServiceImpl.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/service/RecommendationServiceImpl.java)
* **Description**: Generates ranked train route recommendations for passengers based on origin, destination, preferred class, and journey schedules.
* **Key Capabilities**:
  * Anti-Hallucination Grounding: Fetches candidate trains directly from `train-catalog-service` before prompting the model. The model is strictly constrained to rank only provided trains.
  * Structured output extraction (`RecommendationResponse`: up to 3 train recommendations with match scores `0.0 - 1.0` and reasoning).
  * Persistence: Stores results in `travel_recommendations` table.
  * Kafka Event Emission: Publishes `RECOMMENDATION` event to Kafka `insight.events`.
  * Rule-Based Fallback: Sorts catalog candidates deterministically by shortest travel duration.

### Feature 6: Executive Operations Intelligence & Network Analytics
* **Implementation**: [`AnalyticsServiceImpl.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/service/AnalyticsServiceImpl.java)
* **Description**: Provides C-suite and Operations Dispatchers with network-wide KPI dashboards and AI-generated strategic insights.
* **Key Capabilities**:
  * Dashboard aggregation from `analytics_snapshots` (total daily bookings, revenue, average occupancy rate, cancellation rate, top passenger corridors).
  * Executive Summary Generation: Produces actionable recommendations, network efficiency score (`0.0 - 1.0`), and identifies the primary bottleneck corridor.
  * Role-Based Access Control: Endpoints strictly protected with `@RequireRoles({ROLE_ADMIN, ROLE_OPERATOR, ROLE_ANALYST})`.
  * Rule-Based Fallback: Generates mathematical summary and predefined operational suggestions when AI is disabled.

### Feature 7: Autonomous Proactive Engagement Engine
* **Implementation**: Package [`com.railconnect.insight_service.engagement`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement)
* **Description**: An autonomous, event-driven module that monitors real-time Kafka streams and delivers context-aware, personalized nudges without user prompting.
* **Processing Pipeline**:
  1. **Kafka Ingestion**: Consumes `booking.events`, `payment.events`, `inventory.events`, `review.events`, `simulation.delay.event`, `simulation.train.state`.
  2. **Idempotency Guard**: [`IdempotencyGuard`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/activity/IdempotencyGuard.java) utilizes atomic Redis `SETNX` (7-day TTL) to ignore duplicate at-least-once delivery.
  3. **Event Normalization**: [`DomainEventNormalizer`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/activity/DomainEventNormalizer.java) transforms diverse domain payloads into a canonical `ActivityEvent`.
  4. **Activity Aggregation**: [`ActivityAggregator`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/aggregation/ActivityAggregator.java) maintains Redis feature stores (`active-bookings:{userId}`, `train-bookings:{trainNumber}`, `activity:{userId}`).
  5. **Trigger Engine**: [`RecommendationTriggerEngine`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/trigger/RecommendationTriggerEngine.java) evaluates events against 5 extensible triggers:
     * **`DelayImpactTrigger`**: Fires when train delay $\ge 20$ minutes. Fans out to all passengers on `train-bookings:{trainNumber}`. Severity: `TIME_SENSITIVE`.
     * **`WaitlistPromotionTrigger`**: Fires when a passenger is promoted from Waitlist/RAC to Confirmed. Severity: `TIME_SENSITIVE`.
     * **`AbandonedSeatHoldTrigger`**: Fires when an inventory seat hold expires without booking. Severity: `STANDARD`.
     * **`PostCancellationRebookTrigger`**: Fires when a voluntary ticket cancellation occurs, suggesting alternative trains. Severity: `STANDARD`.
     * **`PostJourneyReviewTrigger`**: Hourly automated sweep via [`PostJourneyReviewSweepScheduler`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/trigger/PostJourneyReviewSweepScheduler.java) identifying completed journeys lacking passenger reviews. Severity: `LOW_URGENCY`.
  6. **Candidate Generation**: Dedicated generators create concrete recommendation cards with real alternatives from `train-catalog-service`.
  7. **Deterministic Scoring & Ranking**: [`RecommendationEngine`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/recommendation/RecommendationEngine.java) executes 100% deterministic weighted scoring:
     $$\text{Final Score} = 1.0 \times \text{Relevance} + 1.0 \times \text{Urgency} + 0.5 \times \text{HistoricalFeedback}$$
     *(AI is deliberately excluded from ranking decisions to prevent hallucinations and ensure explainability).*
  8. **Delivery Gate & Governance**:
     * Verifies user communication preferences against `user-service`.
     * Checks 6-hour de-duplication window in database.
     * Enforces frequency capping via atomic Redis `INCR` (Standard: 1/category/day; Low urgency: 2/week; Time-sensitive: **never capped**).
  9. **Delivery & Feed**:
     * Persists recommendation in `recommendations` table (status `APPROVED` or `SUPPRESSED` with full score breakdown).
     * Publishes `InsightEventPayload` to Kafka topic `insight.events`, which `notification-service` consumes and pushes over WebSocket STOMP (`/user/queue/insights`).

### Feature 8: Closed-Loop User Feedback & A/B Experimentation
* **Implementation**: Packages [`engagement/feedback`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/feedback) and [`engagement/api`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/api)
* **Description**: Closes the recommendation loop by recording user interactions and feeding them back into future ranking strategies.
* **Capabilities**:
  * Interaction Endpoints: Tracks `impression`, `click`, and `dismissal`.
  * Feedback Persistence: Stored in `feedback_events` table with database-level uniqueness constraint (`UNIQUE(recommendation_id, type)`).
  * Dynamic Ranking Feedback: [`HistoricalFeedbackRankingStrategy`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/recommendation/HistoricalFeedbackRankingStrategy.java) reads past interaction history to adjust weights for future candidates.
  * Explainability: Endpoint `/api/v1/recommendations/{id}/explanation` exposes why a recommendation was shown, its score breakdown, and trigger origins.
  * A/B Experiment Assignment: [`ExperimentAssignmentService`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/feedback/ExperimentAssignmentService.java) handles user variant assignment and persists it in `experiment_assignments`.

### Feature 9: RAG Knowledge Base Management
* **Implementation**: [`KnowledgeBaseIngestionService.java`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/ai/rag/KnowledgeBaseIngestionService.java)
* **Description**: Manages semantic ingestion of markdown knowledge bases into the Qdrant vector store (`insight_knowledge_base` collection).
* **Included Knowledge Assets** ([`src/main/resources/knowledge/`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/knowledge)):
  * `cancellation-refund-policy.md`: Official railway cancellation rules, clerkage charges, refund tiers by time window, and RAC/WL refund policies.
  * `station-facilities.md`: Comprehensive guides to executive lounges, cloak rooms, IRCTC Retiring Rooms, battery-operated buggies, and Wi-Fi services across major terminals (NDLS, MMCT, HWH, MAS).
  * `punctuality-and-operations-glossary.md`: Explanations of operational terms: Right Time Departure (RTD), Headway, Loop Lines, Interlocking, and Speed Restrictions.
* **Capabilities**:
  * Idempotent Ingestion: Checks Redis key `railconnect:insight:rag:knowledge_ingested` on boot to eliminate redundant embedding generation.
  * Safe Embedding Probes: Tests embedding dimensions before adding vectors.
  * Admin Re-ingest Endpoint: Secure POST endpoint to re-index documents on demand.

---

## 5. Complete REST API Reference

All endpoints return responses wrapped in the canonical `ApiResponse<T>` envelope.

### 5.1 AI & Analytics Surface (`/api/v1/ai`)
Handled by [`InsightController`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/controller/InsightController.java):

| Method | Path | Required Role / Header | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/ai/providers/status` | Public | Returns status of LLM providers (Gemini/OpenAI), active model, memory, RAG, and cache states |
| `POST` | `/api/v1/ai/chat` | `X-User-Id` (optional) | Multi-turn conversational chat with AI Concierge using tools, memory, RAG, and semantic cache |
| `GET` | `/api/v1/ai/conversations` | `X-User-Id` (optional) | Retrieves all historical chat conversations for the authenticated or guest user |
| `GET` | `/api/v1/ai/conversations/{id}/messages` | `X-User-Id` (optional) | Retrieves all messages and executed tool names for a specific conversation |
| `GET` | `/api/v1/ai/recommendations` | `X-User-Id` (optional) | Retrieves saved travel recommendations for the user or triggers default route discovery |
| `POST` | `/api/v1/ai/recommendations/generate` | `X-User-Id` (optional) | Generates and persists real-time AI-ranked train recommendations for specified corridor and class |
| `POST` | `/api/v1/ai/predict/price` | Public | Predicts dynamic fare surge multiplier, demand level, and recommendation based on real inventory |
| `GET` | `/api/v1/ai/predict/delay` | Public | Forecasts delay minutes and delay risk for a train grounded in live simulation signals and InfluxDB |
| `GET` | `/api/v1/ai/analytics/dashboard` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_ANALYST` | Retrieves daily railway network KPI snapshot (bookings, revenue, occupancy, cancellation rate) |
| `GET` | `/api/v1/ai/analytics/insights` | `ROLE_ADMIN`, `ROLE_OPERATOR`, `ROLE_ANALYST` | Generates AI strategic operational insights, bottleneck corridor analysis, and efficiency score |
| `POST` | `/api/v1/ai/rag/reingest` | `ROLE_ADMIN`, `ROLE_OPERATOR` | Triggers forced or idempotent re-ingestion of knowledge markdown files into Qdrant |

### 5.2 Proactive Engagement Surface (`/api/v1/recommendations`)
Handled by [`EngagementController`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/api/EngagementController.java):

| Method | Path | Required Role / Header | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/recommendations/me` | `X-User-Id` (optional) | Returns paged offline feed of proactive recommendation cards delivered to the user |
| `POST` | `/api/v1/recommendations/{id}/impression` | `X-User-Id` (optional) | Records that a recommendation card was rendered on the client UI |
| `POST` | `/api/v1/recommendations/{id}/click` | `X-User-Id` (optional) | Records user click-through on a recommendation card |
| `POST` | `/api/v1/recommendations/{id}/dismiss` | `X-User-Id` (optional) | Records user dismissal of a recommendation card |
| `GET` | `/api/v1/recommendations/{id}/explanation` | `X-User-Id` (optional) | Returns transparent scoring breakdown and trigger matching rationale for the recommendation |

---

## 6. Asynchronous Messaging & Event Contracts

### 6.1 Kafka Topics Consumed
Managed by [`ActivityEventListener`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/engagement/activity/ActivityEventListener.java) (Group: `insight-service-group`):

| Topic | Producer Service | Events Captured / Normalized | Action Taken in Insight Service |
| :--- | :--- | :--- | :--- |
| `booking.events` | `booking-service` | `BookingConfirmed`, `BookingCancelled` | Updates `active-bookings:{userId}`, tracks journey for review nudge, triggers cancellation rebooking |
| `payment.events` | `payment-service` | `PaymentCompleted`, `PaymentFailed` | Updates activity timestamp and user journey progression |
| `inventory.events` | `train-catalog-service` | `SeatReleased`, `SeatHeld`, `RACPromoted`, `WaitlistPromoted` | Triggers abandoned hold re-engagement and waitlist promotion alerts |
| `review.events` | `feedback-service` | `ReviewSubmitted` | Marks tracked journey as reviewed; prevents post-journey nudges |
| `simulation.delay.event` | `simulation-service` | `TrainDelayed` | Updates `OperationalSignalService` cache; triggers `DelayImpactTrigger` for affected passengers |
| `simulation.train.state` | `simulation-service` | State updates with `delayMinutes` | Maintains real-time section delay cache for grounding predictions |

### 6.2 Kafka Topics Published
Managed by [`InsightEventProducer`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/java/com/railconnect/insight_service/event/InsightEventProducer.java):

| Topic | Event Type | Aggregate / Key | Downstream Consumer & Purpose |
| :--- | :--- | :--- | :--- |
| `insight.events` | `RECOMMENDATION_GENERATED` | `userId` | Consumed by `notification-service` $\rightarrow$ routed to `/user/queue/insights` STOMP WebSocket |
| `insight.events` | `DELAY_ALERT` | `trainNumber` | Consumed by `notification-service` $\rightarrow$ routed to private user queues or public `/topic/insights` |
| `insight.events` | `SURGE_PRICE_ALERT` | `trainNumber` | Broadcasts pricing warnings for high-demand trains |
| `insight.events` | `TRANSIT_INSIGHT` | `aggregateId` | Broadcasts general operational updates |

---

## 7. Database Schema & Flyway Evolution

Database: `railconnect_insights` (Flyway baseline-on-migrate enabled):

### Migration Summary:
* [`V1__init_insight_schema.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V1__init_insight_schema.sql):
  * `chat_conversations`: Conversation threads (`id`, `user_id`, `title`, timestamps).
  * `chat_messages`: Turn messages (`id`, `conversation_id`, `sender`, `content`, `tools_called`, `created_at`).
  * `analytics_snapshots`: Daily network KPI records (`snapshot_date`, `total_bookings`, `total_revenue`, `average_occupancy_rate`, `cancellation_rate`, etc.).
  * `travel_recommendations`: Persisted on-demand recommendations (`id`, `user_id`, `train_id`, `train_number`, `match_score`, `reason`).
* [`V2__add_proactive_insights.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V2__add_proactive_insights.sql):
  * Introduced initial `proactive_insights` table (superseded in V3).
* [`V3__engagement_module.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V3__engagement_module.sql):
  * Drops `proactive_insights` and creates full engagement schema:
  * `trigger_firings`: Logs every trigger evaluation match (`id`, `trigger_type`, `user_id`, `correlation_id`, `event_id`, `match_context`, `fired_at`).
  * `recommendations`: Complete generated candidate records (`id`, `trigger_firing_id`, `user_id`, `candidate_type`, `title`, `body`, `score`, `score_breakdown`, `category`, `status`, `suppression_reason`, `channel_used`).
  * `feedback_events`: User interactions (`id`, `recommendation_id`, `type`, `conversion_type`, `occurred_at`) with unique index `(recommendation_id, type)`.
  * `experiment_assignments`: A/B testing cohort assignment (`user_id`, `experiment_id`, `variant`, `assigned_at`).
  * `tracked_bookings`: Tracks confirmed tickets to power the `PostJourneyReviewTrigger` without fabricating events.
* [`V4__spring_ai_chat_memory.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V4__spring_ai_chat_memory.sql):
  * `spring_ai_chat_memory`: Standard Spring AI JDBC chat memory table (`conversation_id`, `content`, `type`, `timestamp`, `sequence_id`).
  * [`V5__outbox_and_inbox.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V5__outbox_and_inbox.sql):
    * `outbox_event`: Transactional outbox (`status`, `attempts`, `next_attempt_at`, `lease_owner`, `lease_expires_at`) — the write and the intent to publish commit together.
    * `event_failure`, `replay_job`: Failed-delivery records and replay bookkeeping.
  * [`V6__processed_event_inbox.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V6__processed_event_inbox.sql):
    * `processed_event`: Durable inbox keyed on `event_id`, so a redelivered event is not applied twice.
    * `consumed_event_failure`: Consumer-side failures, distinct from producer-side ones.
  * [`V7__station_intelligence.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V7__station_intelligence.sql):
    * `station_facility`: Verified facility facts (`status` CHECK, one current row per station+category, `source`, `verifiedAt`, validity window).
    * `station_alias`: Alternative station names with a unique normalised form.
  * [`V8__journey_timeline_projection.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V8__journey_timeline_projection.sql):
    * `journey_timeline_item`: Rebuildable milestone projection (`time_kind` CHECK, `aggregate_version`, one row per journey+milestone).
    * `journey_timeline_cursor`: The applied version, so out-of-order events are rejected by comparing one number.
  * [`V9__disruption_cases.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V9__disruption_cases.sql):
    * `disruption_case`: Versioned operational case, deduplicated on `(source_event_id, payload_hash, observed_at)`.
    * `impact_assessment`: Per-booking assessment with `rule_version`, `evidence_refs` and `source_freshness`.
    * `quarantined_signal`: Uninterpretable signals, kept so a malformed producer is discoverable.
  * [`V10__notification_preferences.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V10__notification_preferences.sql):
    * `notification_preference`: Topics, channels, quiet hours as local wall-clock + IANA zone, consent version.
    * `delivery_decision`: Why each message was sent or suppressed (`outcome` CHECK, `suppression_reason`).
  * [`V11__rag_knowledge_registry.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V11__rag_knowledge_registry.sql):
    * `knowledge_document`: SHA-256 `content_hash`, version, effective window, `review_due_at`, `status` CHECK, monotonic `index_version`.
    * `knowledge_chunk`: Per-chunk rows so superseded chunks are deleted by id rather than left retrievable.
  * [`V12__workflow_executions.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V12__workflow_executions.sql):
    * `workflow_execution`: Each run with the bounds it ran under (`status` CHECK, `abort_reason`).
    * `workflow_step`: Per-step outcomes, with `side_effecting` recorded so a non-idempotent step is never replayed.
  * [`V13__accessibility_profiles.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/db/migration/V13__accessibility_profiles.sql):
    * `accessibility_profile`: Nullable needs (unstated is not "not required"), consent + consent version.
    * `station_accessibility_attribute`: `availability` CHECK restricted to `PRESENT`/`ABSENT` — unknown is the **absence** of a row.

---

## 8. Configuration Reference & Feature Flags

Configured in [`application.yml`](file:///d:/VK18/My%20Projects/RailConnect/backend/insight-service/src/main/resources/application.yml) with safe fallback defaults:

| Property | Environment Variable | Default Value | Description |
| :--- | :--- | :--- | :--- |
| `server.port` | `INSIGHT_SERVICE_PORT` | `4007` | HTTP port |
| `spring.datasource.url` | `INSIGHT_SERVICE_DB_URL` | `jdbc:postgresql://localhost:5432/railconnect_insights` | Postgres JDBC URL |
| `spring.ai.openai.api-key` | `OPENAI_API_KEY` | `sk-not-configured` | OpenAI API Secret Key |
| `spring.ai.openai.chat.options.model` | `OPENAI_MODEL` | `gpt-4o-mini` | OpenAI Chat Model |
| `spring.ai.google.genai.api-key` | `GEMINI_API_KEY` | `gemini-not-configured` | Google Gemini API Secret Key |
| `spring.ai.google.genai.chat.options.model` | `GEMINI_MODEL` | `gemini-3.5-flash` | Gemini Chat Model |
| `spring.ai.vectorstore.qdrant.host` | `QDRANT_HOST` | `localhost` | Qdrant gRPC host |
| `spring.ai.vectorstore.qdrant.port` | `QDRANT_GRPC_PORT` | `6334` | Qdrant gRPC port |
| `spring.ai.vectorstore.qdrant.collection-name` | `INSIGHT_QDRANT_COLLECTION`| `insight_knowledge_base` | Vector collection name |
| `railconnect.ai.enabled` | `AI_ENABLED` | `true` | **Master kill switch for all model-backed AI.** Off means no model is called, whatever the per-feature flags say. Does not gate deterministic logic (ranking, eligibility, safety validation), which must keep working when the model is unavailable |
| `railconnect.ai.providers.openai.enabled` | `OPENAI_ENABLED` | `true` | Enables/disables OpenAI provider |
| `railconnect.ai.providers.gemini.enabled` | `GEMINI_ENABLED` | `true` | Enables/disables Gemini provider |
| `railconnect.ai.features.concierge-enabled` | `AI_CONCIERGE_ENABLED` | `true` | Feature flag for AI Concierge |
| `railconnect.ai.features.predictions-enabled` | `AI_PREDICTIONS_ENABLED` | `true` | Feature flag for Delay & Pricing AI |
| `railconnect.ai.features.recommendations-enabled` | `AI_RECOMMENDATIONS_ENABLED`| `true` | Feature flag for AI Travel Recommendations |
| `railconnect.ai.features.operational-insights-enabled`| `AI_OPERATIONAL_INSIGHTS_ENABLED` | `true` | Feature flag for Executive BI Insights |
| `railconnect.ai.features.rag-enabled` | `AI_RAG_ENABLED` | `true` | Enables RAG retrieval in Concierge |
| `railconnect.ai.features.semantic-cache-enabled` | `AI_SEMANTIC_CACHE_ENABLED` | `true` | Enables Redis Semantic Cache in Concierge |
| `engagement.tracking-enabled` | `ENGAGEMENT_TRACKING_ENABLED` | `true` | Feature flag for Proactive Engagement |
| `engagement.triggers.delay-threshold-minutes` | `ENGAGEMENT_DELAY_THRESHOLD_MINUTES` | `20` | Threshold to trigger delay recommendations |
| `influxdb.enabled` | `INFLUXDB_ENABLED` | `false` | Enables InfluxDB historical delay queries |

---

## 9. Resilience, Determinism & Safety Principles

1. **AI Never Mutates Core Data**: The AI layer only reads operational data via read-only tools and generates advisory recommendations. It has no write permissions on train inventory, schedules, or dispatch commands.
2. **Deterministic Engagement Ranking**: Recommendation candidates are scored and ranked using mathematical formulas ($W_R \cdot R + W_U \cdot U + W_F \cdot F$). No generative AI hallucinations determine who gets notified.
3. **Graceful Degradation**: If all LLMs, Qdrant, or InfluxDB become unreachable, every business method gracefully falls back to explicit rule-based algorithms with zero user-facing 500 crashes.
4. **No Synthetic AI Output**: Fallback estimates are explicitly labelled as `"Rule-based estimate"` to guarantee transparency.
5. **Horizontal Concurrency Safety**: Frequency caps and idempotency checks use atomic Redis primitives (`INCR`, `SETNX`), ensuring correctness across scaled service replicas.

---

## 10. Summary Checklist of Present Capabilities

* [x] **Spring AI 2.0.1 Integration**: Complete ChatClient migration with Advisors.
* [x] **Multi-Provider Failover**: Gemini Primary $\rightarrow$ OpenAI Secondary $\rightarrow$ Rule-based fallback.
* [x] **Conversational Memory**: JDBC-backed Postgres Chat Memory surviving restarts.
* [x] **RAG Vector Search**: Qdrant Vector Store with automated document ingestion.
* [x] **Semantic Caching**: Redis semantic cache for high-frequency travel inquiries.
* [x] **Tool Calling**: 4 read-only domain tools with execution tracking.
* [x] **Dynamic Pricing**: AI surge predictor + timeline rule-based fallback.
* [x] **Transit Delay Forecasting**: Grounded in live Kafka simulation streams + InfluxDB.
* [x] **Personalized Recommendations**: Grounded in real train catalog search.
* [x] **Executive Analytics**: KPI summary + bottleneck identification with RBAC.
* [x] **Proactive Engagement Engine**: 5 autonomous triggers + Redis feature store.
* [x] **Closed-Loop Feedback**: Impression, click, and dismissal tracking with ranking feedback.
* [x] **A/B Experimentation**: Consistent cohort hashing and variant persistence.
* [x] **Automated Tests**: 44/44 unit, controller, and integration tests passing.
