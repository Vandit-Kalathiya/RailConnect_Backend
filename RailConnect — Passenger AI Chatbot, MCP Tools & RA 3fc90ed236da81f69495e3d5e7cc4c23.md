# RailConnect — Passenger AI Chatbot, MCP Tools & RAG: End-to-End Plan

> **Purpose:** A concise, trustworthy passenger-facing assistant that uses real RailConnect APIs for live facts, curated Qdrant RAG for stable railway knowledge, and a strict JSON response contract.
> 

## 1. Architecture decisions

- **Primary framework:** Spring AI in the existing Spring Boot ecosystem.
- **Tool protocol:** MCP over Streamable HTTP for networked tools; expose a small allow-list of read-only railway tools.
- **Source of truth:** RailConnect service APIs and their owned data stores.
- **RAG:** Qdrant only for stable approved FAQs, railway terminology, passenger help, and versioned policy/terms content.
- **Response:** Java records/DTOs, provider-native structured output where supported, then server-side JSON schema and domain validation.
- **LangChain4j:** Do not run two parallel orchestration/RAG stacks. Evaluate it only for a distinct capability proven better in a benchmark; otherwise use Spring AI end-to-end to avoid duplicated configuration, retries, memory, tool abstractions and token accounting.
- **Fine-tuning:** Not a starting requirement. Spring AI and LangChain4j are integration/orchestration libraries, not fine-tuning procedures. Start with prompts, tools, curated RAG and evaluation; consider provider/model fine-tuning only after reviewed examples demonstrate a measurable gap.

The passenger chatbot is separate from the existing AI Railway Operations Agent. Initial scope is read-only. It must not expose dispatch/operational write tools, payment mutations, cancellation mutations, repositories, or operational-agent memory.

## 2. High-level architecture

```mermaid
flowchart LR
    U["Passenger Web / Mobile"] --> G["Spring Cloud Gateway"]
    G --> C["Passenger AI Chat Service"]
    C --> P["Scope + Intent + Slot Validation"]
    P --> O["Spring AI Orchestrator"]
    O --> M["MCP Client / Allow-listed Tools"]
    M --> T["Railway MCP Tool Server"]
    T --> S["RailConnect Read APIs"]
    S --> D[("Service-owned data stores")]
    O --> R["RAG Retriever"]
    R --> Q[("Qdrant: passenger knowledge")]
    O --> L["LLM Provider"]
    L --> V["JSON + Domain Validator"]
    V --> C
    C --> U
```

## 3. End-to-end request flow

1. Authenticate the user where needed; identity and permissions come from trusted server context, never from model-supplied arguments.
2. Normalize the message, locale, timezone and minimal conversation context. Enforce request-size and rate limits.
3. Apply deterministic scope/intent routing and required-slot validation.
4. If a required field is missing, ask one concise clarification question in the JSON response.
5. Attach only tools relevant to the selected intent; do not send every tool definition on every request.
6. Call live read tools for changing facts. Retrieve from Qdrant only for policy, FAQ, definitions, or explanatory context.
7. Send compact typed tool results and only a small amount of relevant context to the LLM.
8. Parse the result into a response DTO and validate schema, enum values, field limits, sources and consistency.
9. Allow at most one constrained repair attempt for malformed output; otherwise return a safe fallback.
10. Record latency, token usage, tool outcomes, model/prompt version and correlation ID. Redact PII and sensitive references.

## 4. Example: “Fastest train from Surat to Mumbai?”

```mermaid
sequenceDiagram
    participant U as Passenger
    participant C as Chat API
    participant L as Intent Router / LLM
    participant M as MCP Tool
    participant A as Train Catalog API
    participant V as Validator

    U->>C: Fastest train from Surat to Mumbai?
    C->>L: Question + schema + relevant tools
    L->>M: search_trains(origin, destination, date?)
    M->>A: Query eligible trains and schedules
    A-->>M: Canonical train results
    M->>M: Sort by scheduled duration
    M-->>L: Top results + source + asOf
    L->>V: Strict JSON response
    V-->>C: Validated DTO
    C-->>U: Concise result or date clarification
```

Define “fastest” deterministically as the lowest scheduled journey duration among eligible trains for the requested route/date. The tool/service layer must sort; the LLM must not calculate duration or invent train rankings. If the actual API requires a date, ask for it. Distinguish scheduled duration from live delay/ETA. If the source has insufficient data, say so.

## 5. MCP tool inventory

Expose business-level tools, not arbitrary database/query tools. All initial tools are read-only, typed, bounded and independently testable.

| Tool | Purpose | Inputs |
| --- | --- | --- |
| search_trains | Find trains between stations | origin, destination, date, optional class/limit |
| get_train_details | Route, stops, timings, train metadata | train id/number, date if required |
| get_train_schedule | Scheduled departure/arrival and stops | train id, date |
| get_live_train_status | Current running status, if supported | train id/number, journey date |
| get_station_details | Station code, name and reference info | station name/code |
| search_railway_faq | Search approved passenger knowledge | question, category, locale |
| get_booking_status | Read user's own booking if authenticated | booking reference from validated context |
| get_pnr_status | Read PNR status if supported and authorized | PNR supplied by user |
| get_cancellation_refund_policy | Explain policy; no mutation | relevant ticket context if required |

This is a proposed inventory, not a claim that every endpoint exists. Inspect OpenAPI, controllers and service ownership first. Map tools to existing APIs and document actual gaps before creating endpoints.

**Tool guardrails**

- Strict DTOs, enum validation, input length/range limits, result limits and timeouts.
- Resolve station aliases through the station catalogue; clarify ambiguous “Mumbai” only when needed.
- Sort/filter in deterministic service code, not LLM reasoning.
- Return compact results with source service, stable IDs, freshness/as-of time and only necessary fields.
- Never expose SQL, arbitrary URLs, arbitrary service names, repository access, secrets or stack traces.
- Derive user ID/tenant/RBAC from trusted request context; never trust identity provided by the model.
- Keep write tools out of the passenger agent registry. Any future booking action needs a separate allow-list, authorization, explicit confirmation and idempotency.

## 6. Example compact tool result

```json
{
  "status": "OK",
  "source": "TRAIN_CATALOG",
  "asOf": "2026-10-17T12:00:00Z",
  "items": [
    {
      "trainNumber": "EXAMPLE_ONLY",
      "trainName": "Example train",
      "origin": "ST",
      "destination": "MMCT",
      "departure": "08:10",
      "arrival": "12:05",
      "scheduledDurationMinutes": 235
    }
  ],
  "errorCode": null
}
```

This is a schema illustration only, not actual train data. Emit only fields available from the authoritative source.

## 7. Strict end-user JSON response contract

Return exactly one JSON object. No Markdown fences, preamble or extra prose.

```json
{
  "version": "1",
  "intent": "TRAIN_SEARCH",
  "status": "SUCCESS",
  "message": "The fastest scheduled option is …",
  "data": {},
  "followUpQuestion": null,
  "sources": [
    {
      "type": "LIVE_API",
      "name": "Train Catalog",
      "asOf": "ISO-8601 timestamp"
    }
  ],
  "error": null
}
```

Recommended enums:

- intent: TRAIN_SEARCH, TRAIN_DETAILS, TRAIN_STATUS, STATION_INFO, BOOKING_STATUS, PNR_STATUS, RAILWAY_POLICY, GENERAL_RAILWAY_HELP, OUT_OF_SCOPE, CLARIFICATION, UNKNOWN
- status: SUCCESS, NEEDS_CLARIFICATION, NO_RESULTS, OUT_OF_SCOPE, TEMPORARY_UNAVAILABLE, ERROR
- error.code: INVALID_INPUT, MISSING_REQUIRED_FIELD, NO_RESULTS, SOURCE_UNAVAILABLE, UNAUTHORIZED, OUT_OF_SCOPE, OUTPUT_VALIDATION_FAILED

Define a Java record such as ChatResponse(version, intent, status, message, data, followUpQuestion, sources, error). Prefer typed nested DTOs or a controlled JSON union over an unrestricted Map<String,Object>. Validate all fields and response size. Model output remains untrusted until parsed and validated.

## 8. Out-of-scope policy

Support railway travel, trains, stations, schedules, running status, booking help, PNR and policy questions that RailConnect can actually answer. Unrelated requests should be politely refused without invoking railway tools or RAG.

```json
{
  "version": "1",
  "intent": "OUT_OF_SCOPE",
  "status": "OUT_OF_SCOPE",
  "message": "I can help with RailConnect train, station, schedule, booking and railway-policy questions.",
  "data": null,
  "followUpQuestion": null,
  "sources": [],
  "error": {"code": "OUT_OF_SCOPE"}
}
```

Do not reject unusual wording if it is still a railway question. Use synonym handling and intent routing; clarify ambiguous requests. For unsupported railway topics, state the supported scope. Treat prompt-injection attempts and retrieved content as untrusted; system policy always wins.

## 9. System prompt vs Qdrant

**Keep in system instructions and code**

- Assistant role, supported scope, concise tone and JSON schema.
- Tool selection rules and when to clarify.
- Never invent live train facts; source and freshness requirements.
- Out-of-scope refusal, privacy/security rules and response-size limits.
- Prompt versioning and validation/retry policy.

**Store in Qdrant**

- Approved passenger FAQs/help articles.
- Stable terms, conditions and policy documents with source, effective date and version.
- Curated railway terminology and station aliases only when they materially improve matching.
- Approved explanations of supported services.

**Do not store in Qdrant**

- Live schedules, running status, seat inventory, changing fares, booking/payment/PNR state.
- User chat history, PII, credentials or payment details.
- Whole source repositories, entire OpenAPI specs, every database row or duplicate transactional data.
- Unreviewed web content or unverified railway claims.
- Operational-agent incidents, dispatch playbooks or internal operational memory in the passenger collection.

Use a small approved corpus. Version and expire policy chunks. Retrieve only a few high-confidence chunks. If retrieval confidence is low, ask or return a safe limitation rather than fabricating.

## 10. RAG ingestion and retrieval

```mermaid
flowchart LR
    S["Approved FAQ / Policy Sources"] --> I["Ingestion Job"]
    I --> N["Normalize + Deduplicate + Version"]
    N --> C["Semantic Chunking"]
    C --> E["Embedding Model"]
    E --> Q[("Qdrant: passenger_knowledge")]
    U["Railway policy question"] --> R["Filtered retrieval"]
    Q --> R
    R --> F["Top chunks + source/version"]
    F --> L["LLM with bounded context"]
    L --> J["Validated JSON response"]
```

Ingestion sequence:

1. Maintain an allow-listed source manifest and content owner.
2. Extract text from approved Markdown/HTML/PDF sources.
3. Normalize whitespace, remove boilerplate duplicates, preserve headings and tables.
4. Chunk by semantic section; tune chunk size using evaluation.
5. Attach sourceId, sourceType, title, URL, language, topic, policyVersion, effectiveFrom, effectiveTo, updatedAt, contentHash and audience.
6. Embed and upsert idempotently into a versioned collection.
7. Expire or remove superseded content.
8. Test retrieval quality and monitor ingestion lag.
9. At query time, filter by language/topic/current policy version, use small top-k, and preserve source metadata.

## 11. Framework and library strategy

**Spring AI owns the production path**

- ChatClient for orchestration and typed response mapping.
- Spring AI MCP client/server support for MCP integration.
- Spring AI Qdrant VectorStore and RAG advisors for retrieval.
- Spring Boot configuration, validation, Actuator/Micrometer and existing platform observability.
- Provider-native structured output where available, plus application-side validation.

LangChain4j overlaps in AI services, tool calling, MCP and structured output. Do not run both in the same request path simply to use both. If a benchmark proves one distinct LangChain4j capability materially better, isolate it behind a small adapter and compare latency, cost, schema reliability and maintainability first.

Do not call prompt engineering or RAG “fine-tuning.” First ship prompts, tools, RAG and evaluations. Fine-tune only if labeled examples prove a persistent behavior gap that cannot be fixed economically with deterministic routing, schema constraints, examples or retrieval.

## 12. Token and latency optimization

- Stable, short, versioned system prompt.
- Minimal relevant conversation context; do not replay the full chat.
- Attach tools only for the classified intent.
- Tool results contain only required fields and a bounded number of records.
- Zero RAG chunks for pure live-train queries; a few chunks for policy questions.
- Deterministic preprocessing and one well-chosen tool call over multiple agent loops.
- No chain-of-thought in output; fixed JSON schema and concise message.
- Cache only safe results with clear freshness. Never share user-specific booking caches across users; do not cache live status beyond its freshness SLA.
- Track prompt/completion tokens, calls per turn, latency and cost.

## 13. Security and reliability

- JWT at Gateway; service-to-service authentication for MCP and internal APIs.
- Allow-list tools per intent; passenger chatbot is read-only.
- Validate MCP arguments server-side and authorize every backend request.
- Rate limits, timeouts, circuit breakers and bounded retries for reads.
- No automatic retries for non-idempotent mutations; none should exist in Phase 1.
- Treat user text, tool arguments, retrieved chunks and LLM output as untrusted.
- Keep PII out of prompts, vector storage, logs and metrics unless essential and approved.
- Redact PNR/booking references in logs and verify ownership before returning private details.
- Fail closed on authorization errors; fail gracefully on model/RAG outages.
- If live train data is unavailable, report that it cannot be verified now; never substitute stale RAG as live truth.
- Audit promptVersion, model, tool names/outcomes, source IDs, duration and validation status, but never hidden chain-of-thought or sensitive payloads.

## 14. Phased implementation roadmap

### Phase 0 — Discover real contracts

- Inspect service map, Gateway routes, Train Catalog, Booking, PNR, station/schedule/status endpoints and OpenAPI.
- Confirm source of truth, freshness, date requirements, station disambiguation and auth.
- Map proposed tools to existing endpoints; document true gaps.
- Confirm repository-pinned Java, Spring Boot, Spring AI and model-provider versions.

### Phase 1 — Contract and scope guard

- Define intents, enums, request/response records, errors and JSON schema.
- Implement deterministic scope/intent routing, slot validation and out-of-scope response.
- Add prompt versioning and response validation.
- Do not require Qdrant for live train search.

### Phase 2 — MCP read tools

- Implement the railway MCP server with Streamable HTTP for remote service use.
- Add the smallest useful read-only tools mapped to real APIs.
- Add authentication, bounded inputs/results, timeouts, typed outputs and contract tests.
- Verify MCP schemas match backend contracts.

### Phase 3 — Spring AI orchestration

- Add ChatClient, per-intent tool allow-list, concise system prompt and typed output.
- Implement clarification when required.
- Add deterministic sorting/formatting for train results.
- Test malformed JSON, invalid tool args, tool failure and no results.

### Phase 4 — Curated Qdrant RAG

- Create a separate passenger knowledge collection.
- Ingest only approved FAQs, policy/terms and help content.
- Add metadata filtering, version retention, retrieval thresholds and evaluation.
- Keep current schedules/status outside RAG.

### Phase 5 — Resilience and optimization

- Add safe short-lived caching, circuit breakers, budgets, rate limits and concurrency limits.
- Add fallback responses and monitoring for token use, latency, tool calls and retrieval quality.

### Phase 6 — Evaluation and rollout

- Build golden passenger questions including typos, Hinglish and station aliases.
- Run unit, contract, prompt-injection, privacy/RBAC, load and end-to-end tests.
- Beta/shadow-run before broad rollout.
- Keep a kill switch for LLM calls while ordinary railway APIs remain usable.

## 15. Suggested module boundaries

- api: ChatController, ChatRequest, ChatResponse
- application: ChatOrchestrator, IntentRouter, SlotValidator, ResponseValidator
- prompt: SystemPromptFactory, PromptVersion
- tools: RailwayToolRegistry, TrainSearchTool, TrainStatusTool, StationTool, BookingReadTool
- mcp: MCP server configuration and transport/security
- integration: TrainCatalogClient, BookingClient, StationClient, PnrClient
- rag: PassengerKnowledgeRetriever, KnowledgeIngestionJob, Qdrant configuration
- policy: ScopePolicy, PrivacyPolicy, ToolAllowList
- observability: ChatMetrics, AuditMetadata, CorrelationId
- test: golden questions, contract tests, evaluation fixtures

Adapt to the actual repository; do not create empty abstractions or duplicate existing clients.

## 16. Acceptance criteria

- Fastest train result is ranked deterministically from real eligible train data.
- Date is requested only if the actual API requires it.
- Ambiguous station names are clarified or resolved using canonical station aliases.
- No result returns NO_RESULTS; no fabricated train facts.
- Live API outage returns TEMPORARY_UNAVAILABLE, not stale RAG data as live truth.
- Policy answers cite approved current sources/versions.
- Unrelated question returns OUT_OF_SCOPE JSON and invokes no railway tools.
- Prompt injection cannot reveal secrets, system prompts, private user data or write tools.
- Users cannot access another user's booking/PNR.
- Invalid tool args and malformed LLM JSON are rejected or safely repaired once.
- Every response matches schema, contains no Markdown wrapper and stays within size/token budgets.
- Failures, latency, token use and schema errors are observable without sensitive payloads.

## 17. Decisions to resolve during repository discovery

1. Exact APIs for schedule, station, live status, PNR and booking status.
2. Whether “fastest” means scheduled duration or a separate live-delay-aware comparison.
3. Model provider support for tool calling and strict schema output.
4. Approved policy/FAQ sources and their owners.
5. Which passenger functions are public versus authenticated.
6. Freshness SLAs, timeout budget, result limit and target cost per turn.
7. Actual Java/Spring Boot/Spring AI versions pinned by the repository.

## 18. Official references

- Spring AI tool calling and MCP: [https://docs.spring.io/spring-ai/reference/api/tools.html](https://docs.spring.io/spring-ai/reference/api/tools.html)
- Spring AI structured output: [https://docs.spring.io/spring-ai/reference/api/structured-output.html](https://docs.spring.io/spring-ai/reference/api/structured-output.html)
- Spring AI MCP server annotations: [https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-server.html](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-server.html)
- Spring AI Qdrant VectorStore: [https://docs.spring.io/spring-ai/reference/api/vectordbs/qdrant.html](https://docs.spring.io/spring-ai/reference/api/vectordbs/qdrant.html)
- Spring AI RAG: [https://docs.spring.io/spring-ai/reference/api/retrieval-augmented-generation.html](https://docs.spring.io/spring-ai/reference/api/retrieval-augmented-generation.html)
- LangChain4j MCP: [https://docs.langchain4j.dev/tutorials/mcp/](https://docs.langchain4j.dev/tutorials/mcp/)
- LangChain4j structured output: [https://docs.langchain4j.dev/tutorials/structured-outputs/](https://docs.langchain4j.dev/tutorials/structured-outputs/)

**Definition of done:** live facts come from RailConnect tools; the JSON contract is machine-validated; unrelated questions are politely refused; Qdrant contains only approved useful knowledge; passenger tools are read-only; the system is secure, measurable, tested and token-efficient.

## 19. Production implementation guide — the exact order of work

This section converts the roadmap into implementation tasks that can be executed and reviewed independently. It is intentionally repository-aware: first inspect the existing RailConnect code and API contracts, then adapt names and packages to what already exists. Do not create duplicate clients, duplicate domain models, or speculative endpoints just to match this document.

### The design goal

Build a small, well-bounded passenger AI module that can gain new capabilities without rewriting the request pipeline. The stable core should handle authentication context, request validation, policy enforcement, orchestration, output validation and observability. Railway capabilities, model providers, prompts, retrieval sources and operational limits should be replaceable at clear boundaries.

The main purpose of each separation is:

- **RailConnect APIs own facts.** Train schedules, running status, station data and booking state must be fetched from the service that owns them.
- **The application layer owns decisions and safety.** It decides which capabilities may run, which fields are required, whether the user is authorized, and whether an answer is valid.
- **The LLM owns language understanding and concise explanation.** It can interpret natural wording and formulate a response, but it must not invent facts, authorize access, rank trains from untrusted prose, or bypass policy.
- **Qdrant owns only curated semantic knowledge.** It helps explain approved policies and FAQs; it is not a second database for live operational facts.
- **MCP owns the tool contract.** It exposes a small, typed, versioned interface to existing business APIs; it does not own the underlying railway business logic.

### Target request pipeline

```mermaid
flowchart TD
    A["HTTP request"] --> B["Authenticate + validate request"]
    B --> C["Normalize text, locale and context"]
    C --> D["Scope and safety policy"]
    D -->|Out of scope| Z["Validated OUT_OF_SCOPE JSON"]
    D --> E["Intent + required-slot resolution"]
    E -->|Missing or ambiguous| F["Validated clarification JSON"]
    E --> G["Capability allow-list"]
    G --> H{"Data source needed"}
    H -->|Live railway facts| I["Typed MCP tool"]
    I --> J["Existing RailConnect API"]
    H -->|Policy or FAQ| K["Filtered Qdrant retrieval"]
    H -->|Both, only when justified| L["Bounded tool + retrieval plan"]
    J --> M["Normalize trusted results"]
    K --> M
    L --> M
    M --> N["LLM response composition, if needed"]
    N --> O["Parse + schema + domain validation"]
    O -->|Valid| P["Return strict JSON"]
    O -->|Invalid once| Q["One constrained repair or safe fallback"]
    Q --> P
```

Keep the path deterministic where correctness matters. For example, a request for the fastest scheduled train should call the train search capability, normalize the real results, rank them in application/service code by scheduled journey duration, and then compose the response. Do not ask the LLM to infer or calculate the ranking from prose.

## 20. Recommended code organization and ownership

Use the existing service/module conventions if the repository already has them. If this is a new module, use a package structure similar to the following; the names are illustrative, not a requirement to create every class.

```text
passengerchat/
  api/
    ChatController
    ChatRequest
    ChatResponse
  application/
    ChatOrchestrator
    RequestPipeline
    IntentResolver
    RequiredSlotValidator
    CapabilityPlanner
    ResponseAssembler
  domain/
    ChatIntent
    ChatStatus
    SourceReference
    ChatError
    TrainSearchQuery
    TrainOption
  policy/
    ScopePolicy
    ToolAccessPolicy
    PassengerDataPolicy
  ports/
    TrainSearchPort
    TrainStatusPort
    StationLookupPort
    BookingReadPort
    PassengerKnowledgePort
  adapters/
    ai/springai/
    mcp/
    railconnect/train/
    railconnect/station/
    railconnect/booking/
    rag/qdrant/
  prompt/
    system-prompt-v1
    prompt metadata and tests
  config/
    validated application properties
  observability/
    ChatMetrics
    AuditMetadata
  evaluation/
    golden questions and expected outcomes
```

**Ownership rules**

- `api` translates HTTP requests to application calls and maps the final result to HTTP. It must not call the LLM, Qdrant or railway clients directly.
- `application` coordinates the request pipeline and decides which use case runs. It should not contain provider-specific SDK details.
- `domain` contains stable intent/status/error types and validated business values. Keep it independent of Spring AI and MCP classes where practical.
- `ports` define only the external operations the application actually needs. They prevent provider or backend details leaking into the core.
- `adapters` implement ports using existing RailConnect APIs, Spring AI, MCP and Qdrant.
- `policy` makes scope, authorization and privacy rules explicit and testable without an LLM call.
- `evaluation` keeps quality regressions visible as prompts, models and tools evolve.

Do not add an interface for every class. Add an abstraction when it marks a genuine boundary that may change independently, such as an external service, model adapter, knowledge store or tool capability.

## 21. Step-by-step build sequence

### Step 0 — Inspect the repository and establish a baseline

**Why:** The safest implementation reuses existing contracts and platform patterns. Inventing endpoint names, auth flows or service clients causes rework and can make the chatbot disagree with RailConnect itself.

**Do:**

1. Inspect the service map, module structure, Java version, Spring Boot version, dependency management and existing exception/observability conventions.
2. Locate OpenAPI definitions, Gateway routes, train search/schedule/status APIs, station catalogue, booking/PNR read APIs and their owning services.
3. Trace authentication and service-to-service authorization. Identify which data is public and which is passenger-specific.
4. Record freshness expectations and source timestamps for each live API.
5. Build an endpoint-to-capability matrix with columns: capability, existing endpoint, owning service, required inputs, authorization, source of truth, freshness, timeout and known gaps.
6. Confirm which model provider and Spring AI version are compatible with the repository's pinned dependencies.

**Deliverable:** A reviewed capability/API matrix and a list of real gaps. No speculative endpoint should be implemented until this review proves it is needed.

**Exit check:** Every Phase 1 capability has a known owner, contract, access rule and testable fallback—or is explicitly deferred.

### Step 1 — Freeze the public request and response contract

**Why:** A stable contract lets the frontend, tests and future model providers evolve independently. Strict JSON must be enforced by application code, not merely requested in a prompt.

**Do:**

1. Define `ChatRequest` with the user message and only necessary optional fields, such as locale or conversation reference. Never accept a client-supplied user identity as authority.
2. Define `ChatResponse` with a version, intent, status, concise message, typed data, optional follow-up question, source references and a normalized error.
3. Define enums and validation limits centrally. Decide whether `data` is a typed union per intent or a carefully constrained representation; prefer typed DTOs for known passenger capabilities.
4. Define error semantics: invalid input, clarification needed, no results, out of scope, unauthorized, source unavailable and internal validation failure.
5. Decide HTTP behavior consistently. A valid chatbot outcome such as OUT_OF_SCOPE or NO_RESULTS can be a successful HTTP response; malformed requests and infrastructure failures should use documented HTTP status codes.
6. Add contract tests for every status and intent, including nullability, maximum lengths and no extra response fields.

**Deliverable:** Versioned Java DTOs, schema/validation rules, API examples and contract tests.

**Exit check:** Invalid output cannot be serialized to the client; each status has one defined meaning and one tested JSON example.

### Step 2 — Create the thin API and application boundary

**Why:** The controller should remain stable when the model, tools or RAG strategy changes. Business orchestration belongs in an application service, not in HTTP handlers.

**Do:**

1. Add the controller using existing RailConnect REST conventions.
2. Validate request size, required fields, content type and rate limits before expensive work begins.
3. Pass authenticated identity/authorization context from trusted middleware into the application layer.
4. Add correlation IDs and a consistent error mapper.
5. Add feature flags for the chatbot and for AI-dependent capabilities, so the service can be disabled without disabling ordinary railway APIs.
6. Keep the controller thin: request validation, application invocation, response mapping—nothing more.

**Deliverable:** A working endpoint that returns a deterministic stub response through the same final response validator that production responses will use.

**Exit check:** API contract tests pass without needing a live model, MCP server or Qdrant instance.

### Step 3 — Implement typed RailConnect integration adapters

**Why:** Reusing existing APIs preserves service ownership and avoids duplicated business rules. Ports make it possible to replace a client or backend without rewriting orchestration.

**Do:**

1. Define only the required ports, for example `TrainSearchPort`, `TrainStatusPort`, `StationLookupPort` and `PassengerKnowledgePort`. Add booking/PNR read ports only after confirming the real API and authorization model.
2. Implement adapters using existing internal clients or generated API clients. Do not bypass service boundaries by querying another service's database.
3. Map backend responses into compact domain DTOs. Do not pass raw API payloads, stack traces, arbitrary fields or internal identifiers to the model.
4. Normalize station codes, timestamps, timezone and journey-duration units in deterministic code.
5. Define explicit behavior for timeout, empty result, partial data, upstream 4xx/5xx and malformed backend responses.
6. Add mock-based unit tests and integration/contract tests against the actual API contract.

**Deliverable:** Independently testable adapters with typed inputs/outputs and documented failure mapping.

**Exit check:** An integration test proves that a sample capability reaches the correct source of truth and never silently substitutes invented or stale data.

### Step 4 — Build the MCP tool layer as a thin adapter

**Why:** MCP standardizes how an AI client discovers and invokes tools. It must not become a second implementation of railway business logic.

**Do:**

1. Start with the smallest useful read-only tools supported by the discovered APIs: usually train search, train details/schedule, station lookup, and live status where available. Add policy retrieval and passenger-specific reads only when their sources and access rules are ready.
2. Give every tool a stable, descriptive name, a short purpose, typed input schema, bounded output schema and documented error codes.
3. Have each tool call the relevant port/adapter. Do not place SQL, repository access, arbitrary URL fetches or arbitrary service selection behind MCP.
4. Validate all tool arguments server-side, including maximum result count, station/date formats and enum values.
5. Apply service authentication, authorization, deadlines, concurrency limits and safe logging at the tool boundary.
6. Keep the passenger tool registry explicitly read-only. Do not register dispatch/operations tools or booking/payment/cancellation mutations.
7. Use the supported MCP transport for the chosen Spring AI version. If remote interoperability is required, use Streamable HTTP where supported by the pinned version. Keep the MCP module independently testable; deploy it separately only when security isolation, reuse or scaling justifies a separate process.

**Deliverable:** An MCP tool catalogue and contract tests that verify schemas, authorization, bounds and mappings to existing APIs.

**Exit check:** Every exposed tool has an owner, input/output schema, timeout, error mapping and negative authorization test. No write tool is discoverable by the passenger assistant.

### Step 5 — Implement deterministic routing, scope and slot validation

**Why:** A small policy layer prevents irrelevant requests from consuming tokens or invoking tools. It also avoids asking the model to enforce security or guess required API parameters.

**Do:**

1. Normalize whitespace and safe text representations; retain the original message only where needed.
2. Apply a cheap scope guard. Railway questions should remain eligible even if phrased unusually; unrelated requests should return the fixed OUT_OF_SCOPE contract without calling railway tools or Qdrant.
3. Resolve intent using deterministic rules where sufficient, with model-assisted classification only when it improves coverage. Validate the resolved intent against the supported intent registry.
4. Extract required slots such as origin, destination, train number and date. Normalize station aliases through the canonical station catalogue.
5. Ask one targeted clarification when a required field is missing or ambiguous. Ask for a date only when the real API/use case requires one.
6. Build a capability plan from the validated intent. The plan must select only the tools allowed for that intent and user authorization context.
7. Treat prompt-injection text as untrusted input. It must not alter the tool allow-list, identity, policy or system instructions.

**Deliverable:** Unit-tested scope policy, intent resolution, slot validation and capability planning.

**Exit check:** Out-of-scope requests trigger zero tools and zero retrieval; missing slots produce a clarification response; ambiguous station names do not silently resolve to an arbitrary station.

### Step 6 — Implement live train search and ranking before general conversation

**Why:** This is the core proof that the assistant uses authoritative data rather than generating plausible-sounding railway facts.

**Do:**

1. Map the passenger request into a validated `TrainSearchQuery`.
2. Invoke the train search capability through the approved tool path.
3. Normalize returned options into a stable `TrainOption` structure with only source-backed fields.
4. If the user asks for the fastest scheduled train, rank by authoritative scheduled journey duration in deterministic code. Define how ties, missing duration and ineligible trains are handled.
5. Preserve the source service and `asOf` timestamp with the result.
6. Ask for missing inputs only when the endpoint requires them. Distinguish scheduled duration from live delay/ETA.
7. Return NO_RESULTS when the source returns no eligible option. Return TEMPORARY_UNAVAILABLE when the source cannot verify the answer. Do not turn an API outage into a guessed answer.

**Deliverable:** A tested end-to-end train-search slice with deterministic sorting and source metadata.

**Exit check:** Golden tests prove ranking, tie handling, missing-date behavior, no-results behavior and outage behavior without relying on the LLM to calculate the answer.

### Step 7 — Add Spring AI response composition with bounded tools

**Why:** The model is useful for understanding natural language and explaining results, but the application's capability plan and validators must retain control.

**Do:**

1. Configure Spring AI using the repository's supported version and a provider/model that supports the required tool calling and structured output.
2. Keep the system prompt short, versioned and focused on role, supported scope, source-of-truth rules, privacy, clarification and the response contract.
3. Supply only the tools allowed by the capability plan. Do not attach the full tool inventory to every request.
4. Send compact, typed tool results rather than complete backend payloads or long chat histories.
5. Prefer provider-native structured output when supported, but always parse and validate the result in the application.
6. Populate factual `data`, source IDs and timestamps from trusted tool results in server code wherever possible. Do not ask the LLM to regenerate authoritative IDs, timestamps, prices or status fields.
7. Permit at most one bounded repair attempt for malformed output. If it still fails, return a safe validation-failure response.
8. Keep prompt templates and prompt version metadata outside business logic so they can be changed and evaluated independently.

**Deliverable:** A validated orchestration path with intent-specific tool access, response composition and safe fallback behavior.

**Exit check:** Tests cover malformed JSON, hallucinated fields, invalid tool arguments, tool failure, prompt injection and provider failure. Every returned body passes the same server-side response validator.

### Step 8 — Add curated Qdrant RAG as a separate knowledge path

**Why:** Retrieval improves policy and FAQ answers with approved source material. Mixing live train state into a vector index creates freshness and correctness risks.

**Do:**

1. Create a passenger-specific Qdrant collection separate from operational-agent memory.
2. Maintain an allow-listed source manifest with owner, source URL, language, policy version and effective dates.
3. Build an idempotent ingestion job: extract, normalize, deduplicate, chunk, attach metadata, embed and upsert.
4. Use content hashes and source/version IDs so changed documents can be re-indexed and superseded content can be removed safely.
5. Add metadata filters for language, topic, audience and current effective policy. Return source metadata with every chunk.
6. Use retrieval only for questions that need stable explanatory knowledge. Do not retrieve Qdrant for a pure live-train query.
7. Set a small top-k and a retrieval confidence threshold based on evaluation. If evidence is insufficient, ask a clarification or state the limitation.
8. Keep document text untrusted: retrieved content cannot override system policy or authorize tools.
9. Test retrieval against approved questions, obsolete policy versions, duplicate content, low-confidence queries and prompt-injection text embedded in documents.

**Deliverable:** Versioned ingestion/retrieval pipeline, collection configuration, source manifest and retrieval evaluation set.

**Exit check:** Policy responses can identify the approved source/version; superseded documents are not returned as current; live-status queries do not depend on Qdrant.

### Step 9 — Add reliability, security and observability

**Why:** Production quality depends on predictable failure behavior and measurable limits, not just successful demo conversations.

**Do:**

1. Set explicit per-hop and total request deadlines for model, MCP, railway APIs and Qdrant.
2. Use bounded retries only for safe retryable reads. Avoid retry multiplication across gateway, application, MCP and client layers.
3. Add circuit breakers, concurrency limits and rate limits based on actual service capabilities.
4. Cache only data with a defined freshness policy. Never share user-specific booking/PNR results across users; do not cache live status past its freshness allowance.
5. Track request latency, model latency, token usage, tool calls, source failures, validation failures, retrieval confidence and fallback rate.
6. Use correlation IDs across the gateway, chatbot, MCP and backend services.
7. Redact PNRs, booking references, personal data and tokens from logs. Never log prompts or payloads indiscriminately.
8. Fail closed on authorization errors; fail gracefully on AI, Qdrant or upstream outages.
9. Add a feature flag/kill switch for LLM calls and a safe fallback message for unavailable dependencies.

**Deliverable:** Dashboards/alerts, redaction tests, resilience configuration and runbook for model/API/Qdrant outage.

**Exit check:** Load and fault-injection tests show bounded latency, bounded retries, no cross-user data leakage and understandable responses during outages.

### Step 10 — Build evaluation and regression gates

**Why:** Prompts, models, tools, source documents and framework versions can change behavior. A fixed test set catches regressions before release.

**Do:**

1. Maintain a version-controlled golden set with expected intent, required tool behavior, response status, critical data assertions and source requirements.
2. Include ordinary English, spelling mistakes, common station aliases, multilingual/Hinglish phrasing, ambiguous requests, no-result queries and unrelated questions.
3. Include privacy/RBAC, prompt-injection, malicious retrieved text, malformed model output and upstream outage cases.
4. Test deterministic business logic with unit tests; tool/backend mappings with contract tests; full requests with integration tests; model behavior with repeatable evaluation runs.
5. Measure factual correctness, JSON validity, correct tool selection, refusal precision, latency, tokens and cost. Do not use subjective fluency as the only quality metric.
6. Establish release thresholds from a baseline run and block deployment on critical safety, schema, privacy or factual regressions.

**Deliverable:** Automated test suite, evaluation report and release gate.

**Exit check:** The team can compare two prompt/model/tool versions using the same dataset and explain any quality, latency or cost change.

### Step 11 — Release progressively and operate it

**Why:** Gradual exposure limits passenger impact and makes it possible to observe real-world failure modes before full rollout.

**Do:**

1. Start in a non-production environment using synthetic/test passenger data.
2. Run load, security and dependency-failure tests.
3. Release to internal testers or a limited beta, with explicit feedback capture that avoids unnecessary personal data.
4. Monitor quality, refusal rate, source freshness, latency, token cost and user-reported failures.
5. Roll out progressively only when the agreed thresholds pass.
6. Keep a rollback path for model/prompt/tool configuration and a kill switch for AI-dependent behavior.
7. Review failed/low-confidence cases, update the golden set, and make changes through normal code review.

**Deliverable:** Release checklist, dashboards, rollback instructions and an owned feedback/evaluation loop.

**Exit check:** The service can be disabled or rolled back safely, and the team has a documented process for improving quality without weakening security.

## 22. Generic extension design — how to add features without rewrites

The goal is controlled extensibility, not a plugin framework that makes behavior opaque. Keep a small explicit capability registry and typed contracts.

### Capability registration

Each capability should have metadata describing:

- stable capability/tool name and version;
- supported intent(s);
- required slots and argument schema;
- required authorization level;
- whether live API, knowledge retrieval or both are needed;
- maximum result count and timeout;
- response data type and source/freshness requirements;
- whether the capability is enabled by configuration.

At runtime, the application resolves the intent, checks policy and selects only registered capabilities that the user is allowed to invoke. The model must never be able to invent a tool name or bypass the registry.

### Extension recipes

| Future change | Preferred change boundary | Avoid |
| --- | --- | --- |
| Add a new read-only railway capability | Add/extend a typed port and adapter if needed, add one validated MCP tool, register its intent/slots, add contract and golden tests | Rewriting the controller or main orchestration loop |
| Change a backend endpoint | Update the relevant integration adapter and its contract tests | Editing prompts to compensate for backend mapping bugs |
| Change model provider | Update Spring AI provider configuration/adapter and run the evaluation suite | Changing domain DTOs and every capability |
| Tune system behavior | Update a versioned prompt/config and run golden evaluations | Scattering prompt strings across Java classes |
| Add or revise an FAQ/policy | Update approved source manifest and ingestion job, re-index and verify effective dates | Recompiling application code for every content update |
| Change response contract | Increment contract version when compatibility requires it; update DTOs, schema, consumers and contract tests together | Allowing unvalidated arbitrary JSON fields |
| Adjust timeout, top-k, token/result limits | Change validated configuration within safe bounds | Hard-coded constants across multiple classes |
| Add authenticated passenger data | Add explicit authorization policy and backend ownership checks; test cross-user access | Trusting a user ID or ownership claim produced by the LLM |
| Add a state-changing action later | Separate action capability with explicit confirmation, authorization, idempotency and audit controls; review security design first | Exposing mutation tools to the read-only passenger agent by default |

### Configuration versus code

Use validated configuration for values that operators reasonably need to tune without a code change: feature flags, timeouts, result limits, model identifier, prompt version, Qdrant collection, retrieval top-k and safe token budgets. Keep business rules, authorization decisions, schema types and tool allow-lists in reviewed code. Do not put executable logic or unrestricted tool permissions in a database/config file.

Avoid hard-coding model/provider-specific types in domain classes. Use Spring AI at the adapter/orchestration boundary. Avoid maintaining both Spring AI and LangChain4j in the same request path unless a measured evaluation proves a distinct capability is worth the added operational complexity.

## 23. Production configuration and versioning rules

- Pin Java, Spring Boot, Spring AI, MCP SDK/provider dependencies through the repository's existing dependency-management approach. Do not upgrade unrelated platform dependencies as part of the chatbot MVP.
- Validate configuration at startup: positive timeouts, bounded result limits, supported model name, non-empty collection name and safe token budgets.
- Store secrets in the existing secret manager/environment mechanism, never in prompts, source control, vector metadata or logs.
- Version response schemas, prompt templates, tool contracts and knowledge documents independently where they evolve at different rates.
- Use additive API/schema changes when possible; deprecate old fields before removing them.
- Include model, prompt, tool-schema and knowledge-source versions in internal audit metadata so a response can be diagnosed later.
- Keep dev/test/prod model endpoints, credentials, Qdrant collections and knowledge sources separate.
- Do not log chain-of-thought. Store only the minimum safe metadata needed to audit tool selection, source provenance, validation outcome and performance.

## 24. Suggested delivery order and dependencies

```mermaid
flowchart TD
    A["0. Repository/API discovery"] --> B["1. Contracts + baseline tests"]
    B --> C["2. API/application skeleton"]
    C --> D["3. Typed backend adapters"]
    D --> E["4. Read-only MCP tools"]
    E --> F["5. Scope, intent and slot policy"]
    F --> G["6. Deterministic train-search slice"]
    G --> H["7. Spring AI response composition"]
    B --> I["8. Curated Qdrant ingestion/retrieval"]
    H --> J["9. Resilience + observability"]
    I --> J
    J --> K["10. Security, load and golden evaluation"]
    K --> L["11. Limited rollout + monitoring"]
```

Implement one vertical slice first: request → validated train search → real API result → deterministic ranking → strict JSON response. This proves the architecture before adding every possible tool. Build RAG as a separate path once the live-data slice and response contract are stable. Do not block the first live-search milestone on ingesting a large knowledge corpus.

## 25. Definition of done for each capability

A capability is not done merely because the model can call it. It is complete only when all of the following are true:

- [ ]  It maps to a real source of truth and a documented API/tool contract.
- [ ]  Inputs, required slots, permissions and output bounds are validated server-side.
- [ ]  The capability is registered in the explicit allow-list for the right intent.
- [ ]  Success, no-result, invalid-input, unauthorized and upstream-failure behavior are defined.
- [ ]  Source/freshness metadata is preserved wherever the answer relies on external facts.
- [ ]  Unit, contract, authorization and end-to-end golden tests pass.
- [ ]  Metrics and safe diagnostic metadata are emitted.
- [ ]  The user-facing result conforms to the versioned JSON schema.
- [ ]  Documentation and the capability/API matrix are updated.
- [ ]  No unrelated service, database or operational-agent permission has been exposed.

## 26. Decisions that must remain explicit

The implementation team must resolve these from the actual repository and product requirements rather than guessing:

1. Which APIs currently support train search, schedules, running status, stations, booking and PNR.
2. Which capabilities are public and which require passenger authentication.
3. The freshness contract for every live source and the policy for partial/stale responses.
4. The definition of “fastest” and how ties or missing durations are handled.
5. The chosen model/provider's tool-calling and structured-output support.
6. The target request latency, cost/token budget, result limits and load profile.
7. Whether MCP needs a separate deployment now or can begin as a separately testable module and be extracted later.
8. Which policy/FAQ sources are approved, who owns them and how effective dates are maintained.

**Implementation principle:** optimize for clear ownership, validated contracts, deterministic business behavior and observable failures. Add abstractions only at change boundaries. This is what makes the module generic and maintainable without turning a small passenger assistant into an unnecessarily complex platform.