# Root Specification: RailConnect Simulation Platform

# [Claude] RailConnect — Train Generation & Real-Time Railway Simulation Platform

> 🧭 **What this is.** RailConnect's next major capability: a production-grade **railway simulation ecosystem** that generates future train schedules, inventory, coaches and seats automatically, then runs those trains through a deterministic real-time operations engine, complete with delays, priority, dispatching, conflict resolution, and an AI operations agent that can recommend but never bypass the deterministic rules.



This space extends the existing RailConnect platform (React/React Native, Spring Boot, Spring Cloud, Kafka, PostgreSQL, Redis, Elasticsearch, Kubernetes) without replacing it. It integrates cleanly with the Train Catalog, Booking, Payment, Notification, and Insight services already defined in the core SAD.




## How this documentation is organized

> 📌 Each section below is its own page, click through for the full detail. This landing page is the map, not the territory.


### Foundations

- Executive Summary and Objectives
- Existing RailConnect Architecture (Context)
- Architectural Principle: AI Never Bypasses Determinism

### Simulation A: Train Generation

- Train Generation Engine
- Data Model: Train Master, Templates and Network Graph
- Conflict Detection and Resolution

### Simulation B: Real-Time Operations

- Simulation Clock and Train Lifecycle
- Dispatcher Engine: Priority, Siding, Junctions, Headway
- Delay Simulation and Propagation

### AI Operations Agent

- AI Railway Operations Agent (Spring AI)
- Autopilot vs Manual: Severity-Based Decision Routing
- Semantic Memory and RAG Architecture (Vector DB, Qdrant)

### Platform Plumbing

- Event Architecture (Kafka)
- APIs and Live WebSocket Contracts
- Service Boundary Decision: Where Does This Live?

### Data Platform

- Time-Series Data Architecture (InfluxDB)

### Experience

- Simulation Control Center (UI/UX)

### Delivery

- Security, Observability and Testing
- Implementation Roadmap & LLD (classes, interfaces, pseudocode)
- Architecture Decision Records (ADR-SIM)
- Success Criteria



---

> 💡 Recommended reading order for a first pass: Executive Summary → Determinism Principle → Train Generation Engine → Simulation Clock → AI Agent → Autopilot vs Manual → RAG Architecture (Qdrant) → Control Center UI → Implementation Roadmap & LLD. That covers the objective, the safety principle, how trains get generated, how they run, how AI assists and increasingly acts on its own within guardrails, what the operator sees, and exactly what to build.


### [Child Page] 01 · Executive Summary & Objectives (ID: 3c190ed2-36da-8139-8e02-c3fa07ac0af2)


### [Child Page] 02 · Existing RailConnect Architecture (Context) (ID: 3c190ed2-36da-815c-a386-cfabbe9d6283)


### [Child Page] 03 · Architectural Principle — AI Never Bypasses Determinism (ID: 3c190ed2-36da-81e6-a4ff-ce8c35922886)


### [Child Page] 04 · Train Generation Engine (ID: 3c190ed2-36da-81ba-9213-dae4bd4ca5e4)


### [Child Page] 05 · Data Model — Train Master, Templates & Network Graph (ID: 3c190ed2-36da-81ba-8b89-c79006bee1d5)


### [Child Page] 06 · Conflict Detection & Resolution (ID: 3c190ed2-36da-8166-ace8-ef7b718e48db)


### [Child Page] 07 · Simulation Clock & Train Lifecycle (ID: 3c190ed2-36da-810a-b21a-ef821111f651)


### [Child Page] 08 · Dispatcher Engine — Priority, Siding, Junctions, Headway (ID: 3c190ed2-36da-817e-81b4-fc7c240971f2)


### [Child Page] 09 · Delay Simulation & Propagation (ID: 3c190ed2-36da-81ff-b288-fa85789e02b2)


### [Child Page] 10 · AI Railway Operations Agent (Spring AI) (ID: 3c190ed2-36da-8144-8317-f59aec73a478)

> 🗃️ **Superseded draft pages, kept for provenance.** A separate session independently drafted the same three capabilities below before they were formalized as pages 19, 20, and 21 above. Their content overlaps heavily and isn't linked into the numbered flow — treat 19/20/21 as canonical (21 now specifies **Qdrant**, not pgvector — see that page), these three as archived first drafts.


### [Child Page] 19 · Autopilot vs Manual — Severity-Based Decision Routing (ID: 3c290ed2-36da-816a-99a7-d4c87b94d88d)


### [Child Page] 10.2 · AI Semantic Memory — Vector DB & RAG Architecture (draft) (ID: 3c190ed2-36da-8152-b8c4-c854e77b3f59)


### [Child Page] 21 · Semantic Memory & RAG Architecture (Vector DB, Qdrant) (ID: 3c290ed2-36da-81b7-823a-d89a7cde65b3)


### [Child Page] 11 · Event Architecture (Kafka) (ID: 3c190ed2-36da-8187-a19c-f64ed70bdf65)


### [Child Page] 12 · APIs & Live WebSocket Contracts (ID: 3c190ed2-36da-8125-882d-fb153a179a87)


### [Child Page] 13 · Service Boundary Decision — Where Does This Live? (ID: 3c190ed2-36da-811c-b065-e4d2d5046beb)


### [Child Page] 10.1 · Autopilot vs Manual Mode — Severity-Based Decision Routing (draft) (ID: 3c190ed2-36da-81d2-be44-e3d263a4d3c2)


### [Child Page] 20 · Time-Series Data Architecture (InfluxDB) (ID: 3c290ed2-36da-8165-ac90-f1aa6b88142a)


### [Child Page] 14 · Simulation Control Center (UI/UX) (ID: 3c190ed2-36da-8147-8d65-dffa015d8a14)


### [Child Page] 15 · Security, Observability & Testing (ID: 3c190ed2-36da-818c-b937-f8a2e17df25b)


### [Child Page] 16 · Implementation Roadmap & LLD (ID: 3c190ed2-36da-8123-9b0c-d8b586d2631e)


### [Child Page] 17 · Architecture Decision Records (ADR-SIM) (ID: 3c190ed2-36da-8177-956d-d4870dda1cc9)


### [Child Page] 18 · Success Criteria (ID: 3c190ed2-36da-8193-9298-c6961358f78f)




---


### [Child Page] 11.1 · Time-Series Data — InfluxDB for Operational Telemetry (draft) (ID: 3c190ed2-36da-811e-87df-d1f64cbbf619)


### [Child Page] 22 · High-Level Design — Entire RailConnect System (ID: 3c290ed2-36da-8150-9073-c0f1db876a37)


### [Child Page] 23 · High-Level Design — Simulation Platform (ID: 3c290ed2-36da-81c5-b5d9-cf6c4dfaa3ee)



---


# Page 01: 01 · Executive Summary & Objectives

# 01 · Executive Summary & Objectives

> 🚄 The goal isn't a random-data generator. It's a living railway network simulation that can answer, at any moment: "Where is Train 12951 right now, why is it delayed, and what did the dispatcher do about it?"


## Two simulation systems, working together

        **Simulation A — Train Generation**

        Automatically generates future train schedules, routes, coaches, seats, and booking inventory on a rolling horizon (today + N days), idempotently.

        **Simulation B — Real-Time Operations**

        Runs generated trains against a simulation clock (1x real-time or accelerated), simulating delays, priority, dispatching, and conflict resolution.



Plus: a **Simulation Control Center** for admins/operators, an **AI Railway Operations Agent** (Spring AI) that recommends but never decides, and a **Live Train Tracking** experience for the frontend.


## Objectives

1. Automatically generate future train schedules, coaches, seats, routes, and timetables — realistically, not randomly.
1. Prevent conflicting train schedules using deterministic validation, not vibes.
1. Simulate trains running in real time, with realistic delays, dispatching, holding, and priority.
1. Track every train live by train number and expose that to the RailConnect frontend efficiently (no per-second polling).
1. Give operators a control center to run, pause, replay, and intervene in simulations.
1. Layer in AI-assisted operations intelligence that is advisory only — the simulation engine remains the source of truth.
1. Support accelerated simulation speeds for dev/test/demo, and 1x for production-like behavior.
1. Integrate cleanly with the existing RailConnect microservices without breaking their bounded contexts.
1. Stay scalable, deterministic, observable, testable, and reproducible.

## What this deliberately does NOT do

> ⚠️ This is a **simulation environment**, not a controller for real railway infrastructure. Simulation commands stay inside the simulated world. AI autonomy never exceeds Level 4 (propose + validate) for anything resembling production rail control — full autonomy (Level 5) is explicitly out of scope.


## Requirement provenance

| **Source** | **What it defines** |
| --- | --- |
| Existing RailConnect SAD | Service boundaries, tech stack, event conventions this project must respect |
| This simulation brief | Functional scope, AI safety boundary, UI requirements, success criteria |
| Research-backed decisions | Choice of scheduling approach, clock design, CQRS/event-sourcing scope — documented per topic with trade-offs |


---


# Page 02: 02 · Existing RailConnect Architecture (Context)

# 02 · Existing RailConnect Architecture (Context)

> 🚧 Do not replace this. Extend it. Every design choice in this documentation is checked against these boundaries first.


## Current platform

React / React Native · Spring Boot · Spring Cloud · Spring Cloud Gateway · Eureka · Spring Cloud Config · PostgreSQL · Redis · Apache Kafka · Elasticsearch · Docker · Kubernetes · Prometheus · Grafana · Zipkin · ELK · JWT · RBAC · event-driven microservices.


## Existing service ownership

| **Service** | **Owns** |
| --- | --- |
| API Gateway | Routing, auth, rate limiting |
| User Service | Profiles, saved passengers, preferences |
| Train Catalog Service | Train metadata, routes, stations, schedules, coaches, seats, inventory, seat allocation, RAC, waitlist |
| Booking Service | Booking orchestration, fare calculation, PNR generation, saga coordination |
| Payment Service | Payments, cancellation, refunds, transaction ledger |
| Insight Service | AI assistant, recommendations, analytics, AI-related intelligence |
| Review Service | Ratings and reviews |

## The gap this project fills

> 📍 The existing SAD **intentionally deferred**: Live Train Running Status, Live Train Tracking, and Advanced Delay Prediction. That deferred scope is exactly what this documentation covers.

See **13 · Service Boundary Decision** for whether this new capability extends Train Catalog Service or becomes its own Railway Operations / Simulation Service.



---


# Page 03: 03 · Architectural Principle — AI Never Bypasses Determinism

# 03 · Architectural Principle — AI Never Bypasses Determinism

> 🔒 This is the single most important rule in the entire simulation platform. Every other design decision defers to it.


## The required pipeline

```mermaid
flowchart TD
    AI["AI: Recommendation / Prediction / Optimization"] --> RULES["Deterministic Rules & Constraint Validation"]
    RULES --> ENGINE["Simulation / Operations Engine"]
    ENGINE --> STATE["State Change"]
    STATE --> KAFKA["Kafka Event"]
    KAFKA --> STORE["Redis / PostgreSQL"]
    STORE --> WS["WebSocket / SSE"]
    WS --> DASH["Live Dashboard"]
```


## What the AI may recommend

Add delay · hold train · change priority · use siding · reorder dispatch · adjust timetable · predict congestion · predict delay propagation · recommend alternate platform · recommend conflict resolution.


## What the AI must never do

> 🚫 Directly mutate simulation state. Every AI action — with no exceptions — passes through the full validation pipeline below before execution.


## Every AI action's required path

```mermaid
flowchart LR
    A[AI Proposal] --> B[Tool Schema Validation]
    B --> C[Permission Validation]
    C --> D[Railway Rule Validation]
    D --> E[Conflict Detection]
    E --> F[Simulation State Validation]
    F --> G[Action Approval]
    G --> H[Execution]
    H --> I[Audit Event]
```


## Layers of authority

| **Layer** | **Role** |
| --- | --- |
| AI model | Advisor + Predictor + Reasoning layer only |
| Simulation engine | Source of truth for what's happening |
| Database / state engine | Authoritative state |
| Deterministic rules engine | Safety / constraint authority |
See **10 · AI Railway Operations Agent** for tooling, autonomy levels, and audit design built on top of this principle.


---


## 🔐 Governance Extension — Autopilot, Manual Mode & AI Decision Policy

The original rule remains authoritative: **AI never directly mutates simulation state**. The new autonomy modes only decide whether a validated proposal waits for human approval; they do not remove deterministic validation. fileciteturn17file0


### Policy matrix

| Mode | Critical | High | Medium | Low |
| --- | --- | --- | --- | --- |
| **Autopilot** | Human approval | Auto-execute after validation | Auto-execute after validation | Auto-execute after validation |
| **Manual** | Human approval | Human approval | Auto-execute after validation | Auto-execute after validation |
Severity must be computed by deterministic policy logic using impact, safety-rule relevance, number of affected trains, expected cascade, resource/infrastructure impact, reversibility, confidence and blast radius. The LLM cannot lower severity to bypass approval.


### Mandatory fail-safe

If policy evaluation, validation, required state, RAG retrieval or the LLM is unavailable, the system fails closed to **recommendation/manual review**. No autonomous write is allowed.


### Decision pipeline

```mermaid
flowchart LR
    A["AI proposal"] --> B["Schema validation"]
    B --> C["Permission validation"]
    C --> D["Severity classification"]
    D --> E["Mode policy"]
    E -->|"Approval required"| F["Human approval"]
    E -->|"Auto-execute"| G["Rules + conflict validation"]
    F --> G
    G --> H["Simulation dry-run"]
    H --> I["Execute command"]
    I --> J["Audit + Kafka event"]
```

Every approval must be revalidated against current simulation state before execution to prevent stale approvals.



---


# Page 04: 04 · Train Generation Engine

# 04 · Train Generation Engine


## Rolling booking horizon, not a monthly batch

> 📅 Configurable **TODAY + N DAYS** window (e.g. `generation.horizon.days=30`). Every day, the job ensures required train operations exist out to that horizon. Idempotent — running it twice must never duplicate a train.


## Generation job flow

```mermaid
flowchart TD
    A[Feature Flag ON] --> B[Scheduler]
    B --> C[Determine Required Booking Horizon]
    C --> D[Load Train Templates]
    D --> E[Load Railway Network]
    E --> F[Generate Candidate Operations]
    F --> G[Generate Routes]
    G --> H[Generate Timetable]
    H --> I[Generate Coach Composition]
    I --> J[Generate Seats]
    J --> K[Validate Constraints]
    K --> L[Detect Conflicts]
    L --> M[Resolve Conflicts]
    M --> N[Persist Valid Operations]
    N --> O[Generate Daily Inventory]
    O --> P[Publish Events]
    P --> Q[Update Search Index]
    Q --> R[Update Simulation State]
```

The job supports retry, restart, resume, partial failure recovery, metrics, audit history, dry-run, preview, and rollback where appropriate.


## Spring Batch — use it where it earns its place

> ⚖️ Spring Batch adds real value here because of **restartability** and **partitioned/parallel processing** for large generation runs. Don't reach for it just because it's available — for a small nightly job, a simpler scheduled task may be sufficient. Classify per environment: REQUIRED for high-volume production generation, OPTIONAL for a small dev/demo dataset.


## Train Templates — don't invent coach configs on the fly

Configurable templates (Rajdhani, Shatabdi, Superfast, Express, Regional, Intercity, Passenger) each define typical coach composition, coach types, seat/berth layout, average/max speed, typical halt duration, priority, and operating pattern. The generator introduces **controlled** variation on top of a template — never fully random composition.


## Coach & seat generation

Composition is a function of **Train Type + Template + Route + Expected Demand + Operational Constraints** — not a hard-coded formula. Seat generation is **deterministic**: regenerating a coach configuration must yield the same seat layout every time.

| **Class** | **Berth/Seat types** |
| --- | --- |
| AC 1 Tier | Cabin / Coupe, Berths |
| AC 2 Tier | Lower, Upper, Side Lower, Side Upper |
| Sleeper | Lower, Middle, Upper, Side Lower, Side Upper |
| Chair Car | Numbered seats |
| General | Capacity model appropriate to class |

## Deterministic randomness

> 🎲 `simulationSeed = 20260819` — same seed + network + templates + configuration always reproduces the same dataset. Critical for testing, debugging, bug reproduction, performance testing, and demos.


## Feature flag & configuration

`simulation.train-generation.enabled` supports ON / OFF / DRY_RUN. Paired config: `generation.horizon.days`, `generation.batch.size`, `generation.max.trains.per.route`, `generation.seed`, `generation.conflict.strategy`. Feature flag changes are audited.



---


# Page 05: 05 · Data Model — Train Master, Templates & Network Graph

# 05 · Data Model — Train Master, Templates & Network Graph


## Train Master vs. Train Operation

> 🔑 The distinction that keeps this model sane: **Train Master** (e.g. 12951 "Mumbai Rajdhani") defines the logical train once. **Train Operation** (e.g. 12951 on 2026-09-19) represents one actual simulated journey. Never duplicate master data per journey.

Recommended shape: **Train + TrainSchedule + TrainOperation** (or equivalent). Train Catalog Service already owns Train/Route/Schedule/Coach/Seat master data — this model extends that, it doesn't fork it.


## Railway network as a graph

Stations and Junctions are **nodes**; Track Sections are **edges**. Each section carries: distance, minimum headway, max speed, track type, direction, capacity, electrification, single/dual track, and current occupancy status.

```mermaid
flowchart LR
    A[Station A] --- B[Station B]
    A --- C[Station C]
    B --- D[Station D]
    C --- D
```


## Candidate entity list

<details><summary>Full entity list (click to expand)</summary>

    Train · TrainTemplate · TrainOperation · Route · RouteSegment · Station · Platform · Track · TrackSection · Junction · Schedule · ScheduleStop · Coach · Seat · Simulation · SimulationScenario · SimulationClock · TrainRuntimeState · TrackOccupancy · PlatformOccupancy · DelayEvent · OperationalEvent · DispatchDecision · Conflict · AIRecommendation · AIAction · SimulationSnapshot · GenerationJob · GenerationRun

> ⚖️ Not every entity above earns a table on day one. Normalize where it genuinely reduces duplication; don't create all 28 tables just because they're listed. See 04 for how Train/TrainOperation actually get used.


</details>


## Timetable calculation

Departure, arrival, dwell, and halt duration are **calculated**, not independently randomized, from: route distance + section speed + train type + acceleration/deceleration + station dwell + operational buffer + headway constraints. `scheduledTravelTime + operationalBuffer` keeps schedules realistic rather than physically perfect.

| Station | Arrival | Departure |
| --- | --- | --- |
| Ahmedabad | — | 06:00 |
| Nadiad | 06:45 | 06:48 |
| Anand | 07:05 | 07:07 |
| Vadodara | 07:40 | 07:45 |
| Bharuch | 08:30 | 08:33 |
| Surat | 09:10 | 09:15 |


---


# Page 06: 06 · Conflict Detection & Resolution

# 06 · Conflict Detection & Resolution

> 🚨 One of the most important requirements in the whole platform. A generator that can produce two trains on the same track at the same time isn't a simulation, it's a bug generator.


## What must be detected

Same track overlap · same section overlap · same platform overlap · same junction conflict · insufficient headway · opposing-direction conflict · following-train conflict · same rolling-stock conflict · turnaround conflict · station capacity conflict · siding conflict · route crossing conflict.


## Three layers of defense

| **Layer** | **Role** |
| --- | --- |
| Application validation | Business-rule checks before persistence |
| Database constraints | PostgreSQL **range/exclusion constraints** for non-overlapping resource occupancy — the database itself refuses two trains the same track section at overlapping times |
| Scheduling / constraint engine | Evaluates and resolves conflicts before commit, see below |

## Resolution order (never just delete)

1. Shift departure
1. Shift arrival
1. Change platform
1. Change route
1. Change halt duration
1. Change priority
1. Use alternate track
1. Use siding
1. Reject generation (last resort)

## Configurable priority tiers

| Priority | Class |
| --- | --- |
| 1 | Emergency / critical operational train |
| 2 | Premium high-priority train |
| 3 | Express |
| 4 | Superfast |
| 5 | Regional |
| 6 | Passenger |

## Optimization approach

> 🧩 **Recommendation:** a rule engine + interval scheduling handles the majority of conflict detection cheaply. Reach for a constraint solver (e.g. **Google OR-Tools CP-SAT**) specifically for timetable generation, conflict resolution, platform/track allocation, and train ordering — where multiple valid solutions exist and you want the *best* one, not just *a* valid one. Keep **Optimization** (what's the best plan) architecturally separate from **Simulation Execution** (running that plan) — they have different failure modes and different scaling needs.

Note : We can use **Google OR-Tools CP-SAT **for sure to optimize the overall performance. so yeah we should go with it.** **



---


# Page 07: 07 · Simulation Clock & Train Lifecycle

# 07 · Simulation Clock & Train Lifecycle


## SimulationClock abstraction

> ⛔ Never call `System.currentTimeMillis()` directly throughout the app. Everything reads time through `SimulationClock`.

`getCurrentTime()` · `getSimulationTime()` · `getSpeed()` · `pause()` · `resume()` · `setSpeed()` · `advance()` · `reset()`

Supported speeds: 1x, 1.5x, 2x, 5x, 10x, 30x, 60x, optionally 100x/1000x for dev. **1x must behave like real wall-clock time** — that's the production-like mode.

| **Mode** | **Formula** | **Use case** |
| --- | --- | --- |
| Real-Time | Simulation Time = Wall Clock Time | Production-like behavior; a train scheduled 10:10 that hasn't departed by 10:15 is genuinely 5 min late |
| Accelerated | Simulation Time = Wall Clock Time × Speed Factor | Dev/test/demo — watch a full journey complete in minutes |

## Train lifecycle — explicit state machine, not booleans

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED
    SCHEDULED --> READY
    READY --> BOARDING
    BOARDING --> DEPARTED
    DEPARTED --> RUNNING
    RUNNING --> APPROACHING_STATION
    APPROACHING_STATION --> ARRIVED
    ARRIVED --> DWELLING
    DWELLING --> DEPARTED
    RUNNING --> ARRIVED_DESTINATION
    ARRIVED_DESTINATION --> COMPLETED
    COMPLETED --> [*]
    RUNNING --> DELAYED
    RUNNING --> HELD
    RUNNING --> SIDELINED
    RUNNING --> DIVERTED
    SCHEDULED --> CANCELLED
    RUNNING --> TERMINATED
    RUNNING --> EMERGENCY
```


## Position, speed & dwell simulation

Between stations, the engine tracks distance traveled, percentage complete, estimated position (lat/lon where available), speed, ETA, and remaining distance — using a **simplified speed model** (acceleration / cruising / deceleration / speed restrictions), not full physics. It needs to feel realistic, not be physically perfect.

At each station: **Arrival → Dwell → Departure**. Actual dwell can exceed scheduled dwell (station congestion, passenger volume, operational events) — that difference *is* a delay, tracked explicitly.


## Snapshots for recovery & replay

> 📸 Every ~30 seconds, snapshot: simulationTime, trainStates, trackStates, platformStates, stationStates, activeDelays, activeConflicts. This is what makes recovery, restart, debugging, replay, and "time travel" possible — see 17 for reproducibility guarantees.



---


# Page 08: 08 · Dispatcher Engine — Priority, Siding, Junctions, Headway

# 08 · Dispatcher Engine — Priority, Siding, Junctions, Headway

> 🧠 The Train Dispatcher / Operations Engine is the operational brain: it monitors train, track, station and platform state, detects conflicts, evaluates priority, resolves conflicts, holds/releases trains, assigns platforms, manages junctions, propagates delays, and publishes every decision as an event.


## Simulation engine internals — not one giant service

```javascript
Simulation Engine
├── Clock
├── State Manager
├── Train Runtime Manager
├── Position Engine
├── Delay Engine
├── Conflict Engine
├── Dispatcher
├── Platform Manager
├── Track Manager
├── Station Manager
├── Event Publisher
└── Snapshot Manager
```


## Priority → hold/siding decision

Dynamic priority (e.g. Train A = 10, Train B = 5). If both need the same track, the higher-priority train proceeds; the lower-priority train may wait, slow down, hold at station, use a siding, change platform, or take an alternate path. The engine's decision must be **deterministic** — same inputs, same outcome, every time.


## Junction conflicts

Two trains routed through the same junction from different tracks cannot occupy it simultaneously. The dispatcher determines priority, reserves the junction, allows the first train through, holds the second, then releases and resumes it.


## Track occupancy states

```mermaid
stateDiagram-v2
    [*] --> FREE
    FREE --> RESERVED
    RESERVED --> OCCUPIED
    OCCUPIED --> RELEASED
    RELEASED --> FREE
    FREE --> MAINTENANCE
    MAINTENANCE --> FREE
```

No two incompatible trains may occupy the same protected section, ever.


## Headway management

Minimum separation between trains on the same section, configurable by track type, direction, signal model, train type, and section — e.g. Train A leaves a section at 10:10, Train B cannot enter before 10:12 unless configured railway rules allow otherwise.


## Command model

All state-changing operations go through explicit commands — `StartSimulation`, `PauseSimulation`, `ResumeSimulation`, `ResetSimulation`, `GenerateTrains`, `InjectDelay`, `HoldTrain`, `ReleaseTrain`, `ChangePriority`, `AssignPlatform`, `ResolveConflict` — each passing through Authorization → Validation → Rules → Execution.



---


# Page 09: 09 · Delay Simulation & Propagation

# 09 · Delay Simulation & Propagation


## Realistic, not universal, delay

> 🎲 Not every train should be delayed. Use a configurable probability distribution, seeded for reproducibility.

| Delay range | Probability |
| --- | --- |
| 0–2 min | High |
| 3–5 min | Moderate |
| 6–15 min | Low |
| 15+ min | Rare |

## Delay causes modeled

Signal delay · station congestion · passenger boarding delay · track congestion · preceding train · platform unavailability · junction conflict · operational hold · weather simulation · technical issue · crew-related delay · priority train movement.

Each delay record carries: `delayId, trainId, cause, startTime, duration, affectedSection, severity, createdBy, source, confidence`.


## Propagation — the part that makes it feel real

```mermaid
flowchart LR
    A["Train A delayed 8 min"] --> B["Train A occupies track longer"]
    B --> C["Train B cannot enter section"]
    C --> D["Train B delayed 5 min"]
    D --> E["Train C affected at junction"]
```

The system tracks **Primary delay → Secondary delay → Cascading delay** as distinct, traceable links — not just a single "current delay" number per train. This is what makes "why was Train 12951 delayed" answerable, not just "is it delayed."


## End-to-end delay → dashboard sequence

```mermaid
sequenceDiagram
    participant DE as Delay Engine
    participant SS as Simulation State
    participant CD as Conflict Detection
    participant DP as Dispatcher
    participant PE as Priority Evaluation
    participant SD as Siding Decision
    participant K as Kafka
    participant LP as Live Projection
    participant WS as WebSocket
    participant AD as Admin Dashboard

    DE->>SS: Apply delay to Train A
    SS->>CD: Re-evaluate downstream conflicts
    CD->>DP: Conflict detected with Train B
    DP->>PE: Evaluate priority
    PE->>SD: Decide hold vs siding for lower-priority train
    SD->>SS: Update train + track state
    SS->>K: Publish TrainDelayed, TrainHeld events
    K->>LP: Update live projection
    LP->>WS: Push compact state update
    WS->>AD: Dashboard reflects new state in real time
```


## AI's role here

Delay **prediction** (predicted destination delay + confidence, see 10) is advisory input into this pipeline — it never sets `TrainDelayed` directly. Confidence values must be genuinely calculated (e.g. from historical pattern match strength), never fabricated placeholders.



---


# Page 10: 10 · AI Railway Operations Agent (Spring AI)

# 10 · AI Railway Operations Agent (Spring AI)

> 🔗 Built on **Spring AI**. Read 03 first — this page is that principle made concrete in tooling and UI. Detailed sub-designs live on their own pages: **19 · Autopilot vs Manual** (severity routing) and **21 · Semantic Memory & RAG (Qdrant)** — this page stays the entry point, not a third copy of that detail.


## What the agent does

Monitors operational state · analyzes delays · detects anomalies · predicts delay propagation · detects conflicts · proposes/executes dispatch actions · explains decisions · generates incident summaries · assists administrators.


## READ and WRITE tools — separated, and this is the complete list

| **READ tools** | **WRITE tools — always policy + rules validated (19)** |
| --- | --- |
| `getTrainStatus`, `getTrackStatus`, `getStationStatus`, `getPlatformStatus`, `getActiveDelays`, `getConflicts`, `getTrainSchedule`, `getNearbyTrains`, `calculateConflictImpact`, `getHistoricalIncidents`, `searchOperationalHistory` (21), `simulateAction` | `holdTrain`, `releaseTrain`, `assignPlatform`, `changePriority`, `rerouteTrain`, `applyOperationalDelay`, `recommendDispatchAction` |

## Emergency control: AI Pause / Safe Mode

> 🛑 Independent of the Autopilot/Manual mode setting (19), a single **AI Pause / Safe Mode** switch immediately stops all autonomous execution platform-wide — every proposal, regardless of severity, routes to human review until explicitly resumed. This is the "big red button," separate from and faster than the per-category Autopilot downgrade in 19; it needs its own permission (`AI_EMERGENCY_PAUSE`) and its own prominent control in the Control Center (14).


## Recommendation → execution pipeline

```mermaid
sequenceDiagram
    participant State as Simulation State
    participant Detect as Anomaly Detection
    participant Agent as Spring AI Agent
    participant Tool as Tool Call
    participant Data as Operational Data
    participant Rules as Deterministic Rules Engine
    participant Valid as Constraint Validation
    participant Cmd as Simulation Command
    participant Upd as State Update
    participant K as Kafka Event
    participant Dash as Dashboard

    State->>Detect: Continuous monitoring
    Detect->>Agent: Anomaly flagged (e.g. potential conflict)
    Agent->>Tool: getConflictDetails()
    Tool->>Data: Query operational state
    Data-->>Agent: Train A (Priority 10, ETA 10:12), Train B (Priority 5, ETA 10:13)
    Agent->>Rules: Propose: hold Train B for 4 min
    Rules->>Valid: Track availability, station capacity, safety constraints
    Valid-->>Rules: Valid
    Rules->>Cmd: Action approved (subject to 19's severity/mode gate)
    Cmd->>Upd: Execute hold
    Upd->>K: Publish TrainHeld
    K->>Dash: Dashboard updates
```


## Human approval contract

Every approval request carries: `decisionId, agentId, model, promptVersion, mode, severity, affected trains/resources, proposedAction, rationale, evidence, retrievedContext (21), expectedImpact, simulationDryRunResult, alternativesConsidered, expiry, approver, auditMetadata`. A stale approval (state changed since it was queued) is revalidated or rejected, never executed blind.


## AI audit trail

Every decision records: `decisionId, agentId, model, promptVersion, mode, severity, inputContextRefs, toolCalls, retrievedDocuments (21), proposal, validationResult, simulationResult, approvalState, finalAction, timestamp, simulationId`. No sensitive data stored beyond what's operationally necessary.


## Failure handling

If the LLM, RAG retrieval (21), the policy engine (19), or required operational data is unavailable, the agent fails **closed** — falls back to recommendation/manual review, never executes autonomously on stale or partial information. A RAG failure is never treated as permission to execute.


## Implementation plan

1. Implement `DecisionProposal` as a strict structured contract (full class shape in **16 · Implementation Roadmap & LLD**).
1. Implement the deterministic `SeverityClassifier` and `AutonomyPolicyService` (19) before enabling any autonomous writes.
1. Add `ApprovalWorkflowService` with expiry and stale-state revalidation.
1. Implement WRITE tools as allow-listed commands, never direct repository mutations.
1. Require `simulateAction()` dry-run validation before autonomous writes where feasible.
1. Add Spring AI tool calling with explicit allow-listed tools only.
1. Build the RAG ingestion + retrieval pipeline against Qdrant (21) — **including the historical-data cold-start seeding step**: before the simulation engine starts for the first time (or against a fresh environment), a bootstrap script generates/backfills historical incident, decision, and policy records and ingests them into Qdrant, so the agent isn't reasoning from an empty semantic memory on day one. See `RagColdStartRunner` in 16.
1. Add the InfluxDB telemetry writer (20) and retention/downsampling policies.
1. Add Kafka events for proposals, approvals, executions, and outcomes.
1. Add dashboard queues for Critical/High approvals, a live Autopilot activity feed, and the AI Pause / Safe Mode control (14).
1. Add replay-based tests proving identical inputs produce deterministic rule outcomes.
1. Enable Autopilot gradually: Low → Medium → High; Critical remains approval-gated, always (19).


---


# Page 11: 19 · Autopilot vs Manual — Severity-Based Decision Routing

# 19 · Autopilot vs Manual — Severity-Based Decision Routing

> 💡 **Your idea, formalized.** Refines the old Level 0–5 autonomy model (page 10) into two named operating modes — **Manual** and **Autopilot** — with approval routing driven by a **deterministic severity classification**, not by which level a slider happens to be set to. The goal: cut approval fatigue on routine decisions while keeping a hard, non-negotiable human floor under anything that matters.


## The core rule

> 🔒 **Critical-severity decisions always require human approval, in both modes, no exceptions.** This is what keeps Autopilot consistent with 03 · AI Never Bypasses Determinism — Autopilot removes approval *friction*, it never removes the approval *floor*. Full autonomy (old Level 5) remains impossible by construction.


## Two modes

| **Mode** | **Behavior** | **Who uses it** |
| --- | --- | --- |
| **Manual** | Agent auto-executes Medium and Low severity actions after passing validation. Critical **and** High require human approval. | Default for new operators, training environments, and early rollout |
| **Autopilot** | Agent auto-executes High, Medium, and Low severity actions after passing validation. Only Critical requires human approval. | Experienced operators once trust in the agent's track record is established (see Autopilot Health Guard, below) |

## Severity tiers — what belongs in each

| **Tier** | **Definition** | **Example decisions** |
| --- | --- | --- |
| **Critical** | Safety-relevant, large blast radius, poorly reversible, or materially deviates from historical precedent | Junction override under contested priority, holding a high-priority train past a configured threshold, any action affecting 5+ downstream trains, any action the classifier can't confidently score |
| **High** | Real operational impact, moderate blast radius, generally reversible | Platform reassignment for a priority train, priority change affecting 2–4 downstream trains, delay injection above the historical norm for that route |
| **Medium** | Routine operational adjustment, small blast radius, easily reversible | Single-train hold under the configured threshold, minor platform reassignment with no downstream conflict, delay injection within historical norms |
| **Low** | Read-only or negligible-impact | Recommendation logging, informational congestion prediction, routine dwell-time micro-adjustment already within normal variance |

## Approval matrix

|  | **Manual mode** | **Autopilot mode** |
| --- | --- | --- |
| Critical | 🔴 Human approval required | 🔴 Human approval required |
| High | 🔴 Human approval required | 🟢 Auto-executed |
| Medium | 🟢 Auto-executed | 🟢 Auto-executed |
| Low | 🟢 Auto-executed | 🟢 Auto-executed |

## Who assigns severity — and why it isn't the AI

> ⚠️ **Anti-gaming safeguard.** If the AI could label its own proposal's severity, it could (even unintentionally, through prompt drift or bad incentive alignment) learn to under-report severity to avoid approval friction. So severity is computed by a **separate, deterministic Severity Classification Engine** — plain rule evaluation, not a model call — using inputs the AI cannot directly control: affected-train count, cascade/blast-radius estimate from the Conflict Engine, resource type (junction/track safety-relevant vs. a simple single-train hold), reversibility, deviation from historical norms, and the AI's own stated confidence (used as an input signal, not as the final word — low confidence on a plausibly-Medium action escalates it to High).


## Extended decision pipeline

```mermaid
flowchart TD
    A[AI Proposal] --> B[Tool Schema Validation]
    B --> C[Permission Validation]
    C --> D[Railway Rule Validation]
    D --> E[Conflict Detection]
    E --> F[Simulation State Validation]
    F --> G[Severity Classification Engine]
    G --> H{Current Mode?}
    H -->|Manual| M{Severity?}
    H -->|Autopilot| P{Severity?}
    M -->|Critical or High| APPROVE1[Human Approval Queue]
    M -->|Medium or Low| EXEC1[Auto-Execute]
    P -->|Critical| APPROVE2[Human Approval Queue]
    P -->|High, Medium or Low| EXEC2[Auto-Execute]
    APPROVE1 --> EXEC3[Execution]
    APPROVE2 --> EXEC3
    EXEC1 --> EXEC3
    EXEC2 --> EXEC3
    EXEC3 --> AUDIT[Audit Event: mode + severity + autoExecuted]
```


## Autopilot Health Guard — automatic downgrade, not blind trust

> 🛡️ Autopilot isn't a one-way door. A background monitor watches Autopilot's own track record — rising average delay, rising conflict rate, or a spike in auto-executed decisions that a human later overrides/reverses — and **automatically drops the simulation back to Manual mode** if configured thresholds are breached, logging why. An operator can also switch modes manually at any time, or force one specific action *category* back to Manual-only even while the rest of Autopilot keeps running (e.g. "auto-execute everything except platform reassignments").


## Audit trail additions

Every AI action record (10 · AI Railway Operations Agent) now also carries: `mode` (MANUAL/AUTOPILOT), `severity` (CRITICAL/HIGH/MEDIUM/LOW), `autoExecuted` (boolean), `classifierInputs` (the raw signals that produced the severity score) — so any auto-executed decision is exactly as traceable as an approved one.


## Configuration

`simulation.ai.mode=MANUAL|AUTOPILOT` · `simulation.ai.severity.thresholds.*` (train-count, delay-minutes, and confidence cutoffs per tier, tunable without a redeploy) · `simulation.ai.autopilot.health-guard.enabled` · `simulation.ai.autopilot.health-guard.delay-spike-threshold` · `simulation.ai.autopilot.health-guard.override-rate-threshold`


## Implementation plan

1. Build the Severity Classification Engine as a standalone, deterministic, unit-testable component — no model calls inside it. Ship it running in **shadow mode** first (classifying every proposal, logging the result, changing nothing) so you can validate its output against real operator judgment before it drives any routing.
1. Add `mode` as a per-simulation setting; wire the approval-matrix branch into the existing validation pipeline (03/10) exactly at the point severity is known.
1. Extend the AI audit schema with the four new fields above.
1. Build the Autopilot Health Guard as a scheduled evaluator over recent audit records; start with conservative thresholds and a manual-only rollout of Autopilot mode before trusting it as a default.
1. Update the Control Center UI (14) with the mode toggle and severity-filtered queue — see that page for the UI-side detail.


---


# Page 12: 10.2 · AI Semantic Memory — Vector DB & RAG Architecture (draft)

# 10.2 · AI Semantic Memory — Vector DB & RAG Architecture (draft)

> 🧭 This extends 10 · AI Railway Operations Agent. It gives the agent semantic access to the platform's own history — past incidents, past dispatch decisions and their outcomes, operational playbooks — so it reasons from precedent instead of from the current tick alone.

> 🔒 RAG is a **read-only context enrichment layer**. Retrieved passages augment the prompt the AI reasons over — they never write state directly, and every resulting proposal still passes through the exact same deterministic validation pipeline from page 03. RAG makes the AI's *reasoning* better; it does not touch the *authority* boundary at all.


## What gets embedded (and what doesn't)

| **Embedded (semantic/historical knowledge)** | **Not embedded (stays authoritative, fetched via tools)** |
| --- | --- |
| Resolved delay incidents + their resolutions | Live train position / status |
| Past AI recommendations + human decisions + outcomes | Current track/platform occupancy |
| Operational playbooks and railway-rule documentation | Active conflicts |
| Station/junction operational notes | Current simulation clock state |
| Recurring per-train/per-route delay-cause patterns | Anything requiring up-to-the-second accuracy |
> 💡 The dividing line: semantic search is for **unstructured or historical** knowledge ("has something like this happened before, and what worked"). Anything that must be *current and authoritative* is still a direct tool call into Postgres/Redis/InfluxDB (11.1), never a vector-search result.


## Vector store choice

> ⚖️ **Recommendation: pgvector on the existing PostgreSQL.** It's an extension on infrastructure you already run and operate, avoids introducing a new datastore for launch scope (same "don't over-engineer" discipline as the rest of this platform), and is fully sufficient at the corpus size this system will have for a long time. **Documented upgrade path:** move to a dedicated vector DB (Qdrant, Milvus, or Weaviate) if the embedded corpus grows past roughly 5–10M vectors or retrieval latency/QPS genuinely outgrows pgvector — classify that as FUTURE, not REQUIRED.


## Ingestion pipeline (async, event-driven)

```mermaid
flowchart LR
    K[Kafka: TrainCompleted / AIActionAudited / ConflictResolved] --> C[Ingestion Consumer]
    C --> CH[Chunk & Normalize]
    CH --> EMB[Spring AI EmbeddingModel]
    EMB --> VS[(pgvector store)]
    VS --> META[Metadata: trainType, route, sectionId, severity, outcome]
```

Embeddings are generated **asynchronously** off the same Kafka events the rest of the platform already publishes (page 11) — this never sits on the hot path of an actual dispatch decision. Use Spring AI's `EmbeddingModel` abstraction so the embedding provider is swappable, the same way `ChatClient` keeps the LLM provider swappable elsewhere in the platform.


## Retrieval pipeline (in the AI Gateway's reasoning step)

```mermaid
sequenceDiagram
    participant Agent as Spring AI Agent
    participant RAG as Retrieval Advisor
    participant VS as pgvector Store
    participant Rules as Deterministic Rules Engine

    Agent->>RAG: Query: "conflict at Junction J-12, Train 12951 vs 22901"
    RAG->>VS: Embed query, similarity search + metadata filter (sectionId, trainType)
    VS-->>RAG: Top-k relevant past incidents + resolutions
    RAG-->>Agent: Augmented context injected into prompt
    Agent->>Agent: Reason over live tool data + retrieved precedent
    Agent->>Rules: Proposal (same pipeline as page 03/10)
    Rules-->>Agent: Approved / Rejected
```

Implemented as a Spring AI **Retrieval Advisor** (the framework's retrieval-augmentation pattern) wrapping the existing `ChatClient` call — it's an additive layer in front of the same AI Gateway from page 10, not a parallel path.


## Retrieval quality as a feedback loop

> 🔁 When a human **overrides or rejects** an AI recommendation that was informed by a retrieved precedent, record that as a negative signal against the retrieved passage's usefulness. Over time this down-weights precedents that keep leading to bad recommendations — the same override-tracking mechanism that feeds 10.1's Autopilot circuit breaker doubles as retrieval quality control.


## Security & scope

Embedded content is scoped by the **same RBAC** that governs the AI's tools — the retrieval layer can't surface anything the agent wouldn't already be permitted to see through a direct tool call. No embedding of raw passenger PII; incident records are embedded at the operational-fact level (what happened operationally), not passenger-identifying detail.


## Failure mode

If the vector store is unreachable, the agent degrades to tool-only reasoning (no retrieved precedent) rather than failing the whole recommendation — RAG is an enhancement to reasoning quality, never a hard dependency for the AI to function at all.



---


# Page 13: 21 · Semantic Memory & RAG Architecture (Vector DB, Qdrant)

# 21 · Semantic Memory & RAG Architecture (Vector DB, Qdrant)

> 🧠 Gives the AI Agent semantic memory: the ability to find *similar past situations* ("has a conflict like this happened at this junction before, and what worked?") rather than only reasoning from live structured state. This complements the tool-calling in 10 — it doesn't replace it.


## This still obeys 03 · AI Never Bypasses Determinism

> 🔒 Retrieved context is **grounding input into the AI's proposal** — nothing more. A retrieved precedent can inform what the AI recommends; it cannot skip Tool Schema Validation, Conflict Detection, Severity Classification (19), or human approval on anything Critical. Treat RAG output with exactly the same suspicion as the AI's own reasoning, because that's what it's feeding.


## What gets embedded

| **Source** | **Example content** |
| --- | --- |
| Closed incident / delay records | AI- or operator-written natural-language summaries of what happened and why ("Junction J-14 conflict, 2026-08-12, resolved by holding Train 22841 for 6 min, no cascade") |
| Past AI recommendations + outcomes | What was proposed, whether it was approved/rejected/overridden, and the eventual result — this is what lets the agent learn from its own track record without retraining the model |
| Operational policies & ADRs | This documentation itself — ADR-SIM records (17), railway rule definitions — so the agent can ground recommendations in documented policy, not just pattern-matching |
| Station / junction operational notes | Known quirks ("Platform 3 at Vadodara routinely runs long dwell on weekday mornings") |

## Vector store decision record — Qdrant (confirmed)

> ✅ **Decision: Qdrant**, a dedicated vector database. This supersedes the earlier "start with pgvector, graduate later" framing — the platform is standardizing on Qdrant directly.

| **Option** | **Verdict** |
| --- | --- |
| **Qdrant (chosen)** | Purpose-built HNSW indexing, strong performance at scale with rich payload/metadata filtering, fully self-hostable, first-class Spring AI `VectorStore` support via `spring-ai-starter-vector-store-qdrant`, and runs alongside the platform's existing containerized infra via `spring-boot-docker-compose`  • `spring-ai-spring-boot-docker-compose` for local dev. |
| pgvector (Postgres extension) | Was the deferred-decision default in the earlier draft of this page. Not used now — avoids splitting vector-index tuning concerns into the same database carrying transactional load. |
| Managed/SaaS vector DBs (Pinecone etc.) | Rejected — external third-party dependency for something fully self-hostable. |

## New Spring AI dependencies this decision brings in

| **Dependency** | **Role here** |
| --- | --- |
| `spring-ai-starter-vector-store-qdrant` | The `VectorStore` binding to Qdrant — the interface the ingestion and retrieval pipelines below write to and query |
| `spring-ai-rag` | Spring AI's retrieval-augmentation module — provides the `RetrievalAugmentationAdvisor` / `QuestionAnswerAdvisor` pattern used below instead of hand-rolled prompt-stuffing |
| `spring-ai-tika-document-reader` | Parses non-database sources (PDFs, Word docs) into ingestible text — how Operational Policies & ADRs and Station/Junction notes get in when they aren't already structured rows |
| `spring-ai-redis-semantic-cache` | Caches semantically-similar AI Agent queries in Redis so a near-duplicate situation skips a full LLM + retrieval round-trip — see 10 · AI Railway Operations Agent |
| `spring-boot-docker-compose`  • `spring-ai-spring-boot-docker-compose` | Local-dev convenience — auto-manages the Qdrant container via `docker-compose.yml` locally; optional at runtime, never used in Kubernetes deployments |
Full dependency block and how each piece fits across the whole LLD is consolidated in **16 · Implementation Roadmap & LLD**.


## Ingestion pipeline

```mermaid
flowchart TD
    K[Kafka: incident closed / AI decision recorded] --> SUM[Spring AI: Summarize into natural language]
    DOC[Operational docs: policies, ADRs, station notes] --> TIKA[spring-ai-tika-document-reader]
    TIKA --> CHUNK
    SUM --> CHUNK[Chunk text]
    CHUNK --> EMB[Embedding Model]
    EMB --> META[Attach payload: trainId, stationId, severity, outcome, RBAC scope]
    META --> STORE[(Qdrant Collection: operational_memory)]
```

New incidents and closed AI decisions are embedded **continuously**, driven by the same Kafka events already flowing through the platform (11) — not a nightly batch. The agent's semantic memory grows as operations happen.


## Retrieval pipeline — how it plugs into the existing AI Agent

```mermaid
sequenceDiagram
    participant Detect as Anomaly Detection
    participant Agent as Spring AI Agent
    participant Emb as Embedding Model
    participant VS as Vector Store
    participant Rules as Deterministic Rules Engine
    participant Sev as Severity Classification (19)

    Detect->>Agent: Anomaly flagged
    Agent->>Emb: Embed the current situation
    Emb->>VS: Similarity search + metadata filter (RBAC scope, resource type)
    VS-->>Agent: Top-K similar past incidents, with outcomes
    Agent->>Agent: Reason over live state + retrieved precedent
    Agent->>Rules: Propose action (grounded, cites precedent)
    Rules->>Sev: Continue through the unchanged validation + severity pipeline
```

This adds one new READ tool to the set in 10: `searchOperationalHistory(query, filters)` — same READ/WRITE separation, same permission model, no new privilege.


## Guardrails specific to RAG

- **RBAC-scoped retrieval**: every embedded chunk carries the permission scope of its source data; a query never returns content the requesting context couldn't otherwise see. This is a metadata filter at query time, not a trust assumption.
- **Mandatory citation**: every AI recommendation that used retrieved context must show the source record IDs in the AI Decision Details UI (14) — no unattributed "I recall that..." claims. If it can't cite a real record, it doesn't get to claim precedent.
- **Freshness SLA**: an incident closed at time T should be searchable within a configured window (e.g. 5 minutes) — tracked as a metric (`rag.ingestion.lag`) alongside the other observability metrics in 15.
- **No silent scope creep**: this is precedent retrieval for railway operations context, not a general-purpose knowledge base — don't let ingestion sources expand without a deliberate decision to add them.

## Data model (Qdrant collection)

```javascript
collection: operational_memory
  vector size: matches embedding model dimension (e.g. 1536)
  distance: Cosine

point
  id (uuid)
  vector (float[])
  payload {
    sourceType   // INCIDENT | AI_DECISION | POLICY | STATION_NOTE
    sourceId     // reference to the originating Postgres/Kafka record
    textChunk
    trainId
    stationId
    sectionId
    severity
    outcome
    rbacScope
    createdAt
  }
```

Payload fields double as Qdrant filter conditions at query time (see 16 · Implementation Roadmap & LLD for the full `VectorStore` wiring and the `QdrantFilterBuilder` used for RBAC-scoped, metadata-filtered retrieval).


## Implementation plan

1. Stand up pgvector as an extension on the existing PostgreSQL instance (or a dedicated schema/database if you want isolation from transactional load) — no new infrastructure to provision.
1. Build the ingestion consumer off existing Kafka topics (11); start with just closed incidents and AI-decision outcomes — the two highest-value sources — before adding policy docs and station notes.
1. Add `searchOperationalHistory()` as a new READ tool in the AI Agent's tool set (10), gated by the same permission model as every other tool.
1. Build the citation requirement into the AI Decision Details UI (14) before this ships — don't let ungrounded claims reach an operator.
1. Instrument `rag.ingestion.lag` and retrieval latency as metrics (15).
1. Wire `spring-ai-redis-semantic-cache` in front of the retrieval + LLM call so repeated near-identical situations (e.g. the same recurring platform-3 dwell pattern) don't re-run the full pipeline every time.
1. See **16 · Implementation Roadmap & LLD** for the concrete class breakdown: `EmbeddingIngestionService`, `OperationalMemoryRetriever`, `QdrantCollectionInitializer`, and how they wire into the AI Agent's `ChatClient` via a `RetrievalAugmentationAdvisor`.


---


# Page 14: 11 · Event Architecture (Kafka)

# 11 · Event Architecture (Kafka)

> ♻️ Kafka is already the event backbone in RailConnect. This extends existing conventions — it does not introduce a second messaging system.


## Candidate topics

`train.lifecycle.events` · `train.position.events` · `train.delay.events` · `train.dispatch.events` · `track.occupancy.events` · `station.events` · `platform.events` · `simulation.events` · `simulation.audit.events`

> ⚖️ Don't create more topics than this without a concrete reason — each one needs a justified partition key, ordering requirement, retention policy, and consumer group, not just a name that sounds tidy.


## Ordering & partitioning

Partition key = `trainId` for train-lifecycle/position/delay events, so all events for one train stay strictly ordered. For infrastructure resources, partition by `trackSectionId`, `stationId`, or `junctionId` respectively — same principle, different aggregate.


## Idempotency

Every consumer tolerates duplicates using `eventId, aggregateId, eventVersion, occurredAt`. A duplicate `TrainDeparted` must never depart the train twice — this is checked with the same idempotent-consumer discipline the rest of RailConnect already uses.


## Event catalog

<details><summary>Full event name list (click to expand)</summary>

    TrainScheduled · TrainReady · TrainDeparted · TrainEnteredSection · TrainApproachingStation · TrainArrived · TrainDwelling · TrainDepartedStation · TrainDelayed · TrainHeld · TrainReleased · TrainSidelined · TrainPriorityChanged · PlatformAssigned · PlatformChanged · TrackOccupied · TrackReleased · JunctionReserved · JunctionReleased · TrainCompleted


</details>


## Envelope shape (matches platform convention)

```json
{
  "eventId": "uuid",
  "eventType": "TrainDelayed",
  "simulationId": "uuid",
  "aggregateId": "trainOperationId",
  "version": 1,
  "occurredAt": "2026-09-19T10:15:09Z",
  "payload": { }
}
```


## Event sourcing — evaluated, not defaulted to

> 🧭 **Recommendation:** PostgreSQL state + Kafka event log + periodic snapshots (see 07) is sufficient for this scope. Full event sourcing (rebuilding all state purely by replaying every event from zero) adds real complexity that isn't justified unless replay-from-genesis becomes a hard product requirement rather than a debugging nicety.



---


# Page 15: 12 · APIs & Live WebSocket Contracts

# 12 · APIs & Live WebSocket Contracts


## REST vs. WebSocket — the actual split

| **Use REST for** | **Use WebSocket / SSE for** |
| --- | --- |
| Initial state, search, historical data, train details | Live movement, delay updates, operational events, track/platform changes |
> ⚠️ The frontend must never poll every second for every train. See the projection pattern below.


## Live state projection (protects the frontend from internal noise)

```mermaid
flowchart LR
    ENGINE[Simulation Engine] --> K[Kafka]
    K --> PROJ[Real-Time Projection / Gateway]
    PROJ --> WS[WebSocket / SSE]
    WS --> UI[React Dashboard]
```

Internal events are many and chatty; the projection compresses them into compact per-train state:

```json
{
  "trainNumber": "12951",
  "status": "RUNNING",
  "lat": 21.17,
  "lon": 72.83,
  "delayMinutes": 6,
  "nextStation": "Surat"
}
```


## REST surface

<details><summary>Simulation control</summary>

    `POST /simulations` · `GET /simulations` · `GET /simulations/{id}` · `POST /simulations/{id}/start` · `POST /simulations/{id}/pause` · `POST /simulations/{id}/resume` · `POST /simulations/{id}/reset` · `PATCH /simulations/{id}/speed`


</details>

<details><summary>Generation</summary>

    `POST /simulations/generation/run` · `GET /simulations/generation/runs/{id}` · `POST /simulations/generation/preview`


</details>

<details><summary>Train operations</summary>

    `GET /operations/trains` · `GET /operations/trains/{trainNumber}` · `GET /operations/trains/{trainNumber}/live` · `GET /operations/trains/{trainNumber}/timeline` · `POST /operations/trains/{id}/hold` · `POST /operations/trains/{id}/release` · `POST /operations/trains/{id}/priority` · `POST /operations/trains/{id}/delay`


</details>

<details><summary>Conflicts & AI</summary>

    `GET /operations/conflicts` · `GET /operations/conflicts/{id}` · `GET /ai/recommendations` · `POST /ai/recommendations/{id}/approve` · `POST /ai/recommendations/{id}/reject`


</details>


## WebSocket event protocol

`TRAIN_POSITION_UPDATED` · `TRAIN_STATUS_CHANGED` · `TRAIN_DELAYED` · `TRAIN_HELD` · `TRAIN_RELEASED` · `PLATFORM_CHANGED` · `TRACK_STATUS_CHANGED` · `CONFLICT_CREATED` · `CONFLICT_RESOLVED` · `SIMULATION_TIME_UPDATED` · `SIMULATION_STATUS_CHANGED`

Each carries: `eventId, eventType, simulationId, aggregateId, version, timestamp, payload`.


## Redis's role

Current train state, track/platform occupancy, active clock, active delays, WebSocket fan-out support, distributed locks — all **hot runtime state**. PostgreSQL remains the persistent source of truth; Redis is never treated as one.



---


# Page 16: 13 · Service Boundary Decision — Where Does This Live?

# 13 · Service Boundary Decision — Where Does This Live?


## The three options

| **Option** | **Description** |
| --- | --- |
| A | Extend Train Catalog Service |
| B | Create a dedicated Simulation Service |
| C | Create a Railway Operations Service |

## Recommendation: Option C — a dedicated Railway Operations / Simulation Service

> ✅ Simulation has a fundamentally different **failure mode, scaling profile, and rate of change** than train catalog master data. Bundling them into Train Catalog Service would couple a slow-moving, read-heavy bounded context (routes, schedules, seats) to a fast-moving, write-heavy, stateful one (live clock, dispatch decisions, delay propagation). That's exactly the kind of blended responsibility the rest of RailConnect's architecture explicitly avoids.

Note : Go with Option C as it seems to be looking good for overall performance and reliability.


## Resulting split

| **Service** | **Owns** |
| --- | --- |
| Railway Operations / Simulation Service (new) | Train operations, simulation runs, simulation clock, live train state, delay simulation, dispatching, track occupancy, platform allocation, conflict resolution, operational events, scenarios |
| Train Catalog Service (existing, unchanged) | Train master, routes, schedules, coaches, seats, inventory |
| Booking Service (existing, unchanged) | Booking |
| Payment Service (existing, unchanged) | Payments, refunds |

## Why not Option A or B outright

- **Option A (extend Train Catalog):** would force one service to own both slow-changing master data and a live, ticking simulation clock — different scaling and deployment needs, different on-call risk profile. Rejected.
- **Option B (generic "Simulation Service"):** close, but naming and scoping it as *Railway Operations* (Option C) keeps the bounded context anchored to a real domain concept (dispatching, track occupancy) rather than a generic "simulation" label that invites scope creep into unrelated simulation use cases later.

## Cross-service access rules

> 🔒 Database-per-service still applies. If the Railway Operations Service needs train metadata, it goes through **REST** (calling Train Catalog) or a **Kafka-fed read projection** — never a direct query into Train Catalog's schema.


## CQRS — scoped, not platform-wide

A CQRS split (write model = Simulation Engine, read model = Live Operations Projection optimized for dashboard queries) is justified specifically for the live-operations read path, which has very different query shape than the write path. It is **not** applied to the rest of the platform — introducing it everywhere without this specific justification would be over-engineering.



---


# Page 17: 10.1 · Autopilot vs Manual Mode — Severity-Based Decision Routing (draft)

# 10.1 · Autopilot vs Manual Mode — Severity-Based Decision Routing (draft)

> 🧭 This extends 10 · AI Railway Operations Agent. It replaces a single global autonomy dial with **two named operating modes**, each gated by a **deterministic severity classifier** — so the AI gets to act fast on routine decisions while humans stay firmly in the loop for anything that actually matters.


## The core idea

Instead of one autonomy level for every decision, every AI proposal first gets tagged with a **severity tier**, and that tier — combined with the currently active mode — decides whether it executes immediately or waits for a human. This directly reduces approval-queue fatigue (the thing that makes AI recommendations get rubber-stamped or ignored) without weakening the AI-never-bypasses-determinism rule from page 03.

> 🔒 **Critical design choice:** severity is assigned by a **deterministic rules component** (the Severity Classifier), not by the LLM's own self-assessment. An AI model grading its own risk is exactly the kind of soft authority page 03 exists to prevent. The classifier reads objective inputs — not the AI's opinion of itself.


## Severity tiers

| **Tier** | **Definition** | **Example decisions** |
| --- | --- | --- |
| Critical | Safety-relevant, hard/costly to reverse, touches junction or single-track safety constraints, or affects many trains at once | Emergency stop · safety-driven sideline · network reroute affecting 5+ trains · terminating a train mid-journey |
| High | Meaningful passenger/network impact, reversible, single-train or small-cluster blast radius | Hold a train >10 min · platform change for a high-priority train · dispatch reorder at a busy junction |
| Medium | Local, reversible, limited blast radius | Hold a train ≤10 min · minor platform reassignment · priority nudge within the same tier |
| Low | Routine, well-precedented, minimal impact | Predicted-delay update · minor dwell adjustment · informational recommendation logged for visibility only |

## Classification inputs (deterministic, auditable)

Number of affected trains · reversibility of the action · estimated passenger impact · proximity to safety-critical infrastructure (junction / single-track section) · financial/SLA impact · historical precedent confidence (may be informed by 10.2's retrieval layer, but the final tier assignment is still rule-based, never an LLM self-rating).


## Mode × severity approval matrix

| **Severity** | **Autopilot Mode** | **Manual Mode** |
| --- | --- | --- |
| Critical | Human approval required | Human approval required |
| High | Auto-executed | Human approval required |
| Medium | Auto-executed | Auto-executed |
| Low | Auto-executed | Auto-executed |
> ✅ Notice Critical **always** requires a human, in both modes. Autopilot never reaches the old Level 5 ("fully autonomous") from page 10 — it just widens self-execution from Medium/Low (Manual) to High+Medium/Low (Autopilot). The hard "never Level 5" rule from page 10 still holds exactly as written.


## Decision routing flow

```mermaid
flowchart TD
    A[AI Proposal] --> B[Deterministic Rules & Constraint Validation]
    B --> C{Severity Classifier}
    C -->|Critical| G[Human Approval Queue]
    C -->|High| D{Active Mode?}
    C -->|Medium or Low| E[Auto-Execute]
    D -->|Autopilot| E
    D -->|Manual| G
    G -->|Approved| F[Execute]
    G -->|Rejected| H[Discard + Audit]
    E --> F
    F --> K[Kafka Event]
    K --> L[Audit Trail]
```


## Autopilot trust circuit breaker

> ⚡ Autopilot earns trust continuously, not once. If humans start **overriding or reversing** auto-executed actions above a configurable rate (e.g. >15% of a rolling 50-action window), the system **automatically downgrades Autopilot → Manual** for the affected scope and raises an alert — it doesn't wait for someone to notice degraded AI judgment.

```mermaid
flowchart LR
    A[Auto-Executed Action] --> B[Human reviews outcome later]
    B -->|Overridden/Reversed| C[Override Rate Tracker]
    B -->|Accepted| C
    C -->|Rate exceeds threshold| D[Auto-downgrade to Manual]
    D --> E[AIAutopilotDowngraded event]
    E --> F[Alert admins]
    C -->|Rate within bounds| G[Autopilot continues]
```

Scope the circuit breaker narrowly where useful — e.g. per station, per decision type, or platform-wide — so one noisy junction doesn't force the whole network back to Manual.


## Gradual rollout, not a single switch

Recommend enabling Autopilot **scoped** first (e.g. one region, or only Medium/Low-severity decision types) before widening it — same instinct as a canary deploy. The mode/severity model already supports this: `AI_MODE_CONFIGURE` can be applied per scope, not only globally.


## New platform surface this introduces

| **Category** | **Additions** |
| --- | --- |
| Permissions | `AI_MODE_CONFIGURE`, `AI_AUTOPILOT_TOGGLE`, `AI_AUTOPILOT_OVERRIDE` |
| Events | `AIModeChanged`, `AISeverityClassified`, `AIActionAutoExecuted`, `AIActionQueuedForApproval`, `AIAutopilotDowngraded` |
| Data model | `AIRecommendation.severity`, `AIRecommendation.mode`, `AIRecommendation.autoExecuted`; new `AutopilotCircuitBreakerState` entity |

## UI impact (see 14 · Simulation Control Center)

A prominent **Autopilot / Manual toggle** with current-mode indicator in the AI Operations Center · the approval queue now filters to only what the active mode actually routes to humans (Critical-only in Autopilot, Critical+High in Manual) · a circuit-breaker banner when Autopilot has been auto-downgraded, with the reason and override rate shown · a per-severity action count widget so operators can see how much the AI is actually doing without being asked.



---


# Page 18: 20 · Time-Series Data Architecture (InfluxDB)

# 20 · Time-Series Data Architecture (InfluxDB)

> 📈 InfluxDB is already provisioned in the platform's infrastructure (Observability stack). This extends that existing instance for simulation telemetry rather than standing up new infra.


## The three-way data split

| **Store** | **Holds** | **Why** |
| --- | --- | --- |
| **PostgreSQL** | Train Master, TrainOperation, discrete entities, transactional/audit records | Source of truth for anything with strong consistency needs and low write volume relative to telemetry |
| **Redis** | Current/hot state only — last-known train position, active track/platform occupancy, active clock | Fast point lookups for "what's true right now"; never a history |
| **InfluxDB (new)** | Continuous, high-frequency, timestamped telemetry — the history Redis doesn't keep | Purpose-built for exactly this write pattern at this volume; PostgreSQL alone would strain under 10,000 trains reporting position every few seconds |

## What goes into InfluxDB

| **Measurement** | **Tags** (indexed) | **Fields** (values) |
| --- | --- | --- |
| `train_position` | trainNumber, simulationId, status | lat, lon, speedKmh, percentComplete, delayMinutes |
| `train_delay` | trainNumber, cause, severity | delayMinutes, cascadeCount |
| `track_occupancy` | trackSectionId, occupancyState | durationSeconds |
| `platform_occupancy` | stationId, platformId | durationSeconds |
| `simulation_engine_health` | simulationId | tickDurationMs, simulationLagMs, eventProcessingLagMs |
| `ai_decision_metrics` | mode, severity, autoExecuted | decisionLatencyMs, count |

## Write path — never blocks the simulation tick

```mermaid
flowchart LR
    ENGINE[Simulation Engine] --> K[Kafka: train.position.events, etc.]
    K --> W[InfluxDB Writer Consumer]
    W -->|batched, async| IDB[(InfluxDB)]
```

> ⚡ The engine publishes to Kafka and moves on — it never waits on an InfluxDB write. A dedicated consumer batches and writes asynchronously. If InfluxDB is briefly unavailable, the simulation keeps running; telemetry history has a gap, operational state does not.


## Read path

Grafana queries InfluxDB directly as a native datasource for the Simulation Health, Network Congestion, and Delay Analytics dashboards (15). The frontend's Train Timeline and live-map "trail" (14) read through a thin API in the Railway Operations Service that wraps range queries — the frontend never queries InfluxDB directly.


## Retention & downsampling

| **Resolution** | **Retention** |
| --- | --- |
| Raw (per-tick) | 7 days — enough for recent-incident replay and debugging |
| Downsampled (1-minute rollups) | 90 days — trend analysis, delay-pattern history feeding the RAG pipeline (see 21) |
| Downsampled (1-hour rollups) | 2 years — long-range congestion/seasonality analysis |
Downsampling runs as scheduled InfluxDB tasks (continuous queries), not application code — keep this logic in the database where it belongs.


## Decision record: why InfluxDB over TimescaleDB or plain partitioned PostgreSQL

| **Option** | **Verdict** |
| --- | --- |
| PostgreSQL + partitioned tables | Works at small scale; degrades under high-cardinality, high-frequency writes at the 10,000-train target scale. Adds operational complexity to a database that's also carrying transactional load. |
| TimescaleDB | A reasonable alternative — gets you time-series performance while staying in the Postgres ecosystem. Rejected mainly because InfluxDB is **already deployed** in this platform's Observability stack; adding TimescaleDB would mean running two time-series systems for one job. |
| **InfluxDB (chosen)** | Purpose-built for this write pattern, already provisioned, already a native Grafana datasource. **Classification: RECOMMENDED now, REQUIRED at the 10,000-train / Stress load profile** (see 15). |

## Implementation plan

1. Confirm the existing InfluxDB instance's bucket/org/retention config can host a new `simulation` bucket alongside its current usage — don't share retention policy with unrelated data.
1. Define the measurement schema above; build the Kafka-consuming writer as its own small, horizontally-scalable component (not embedded inside the simulation engine).
1. Wire Grafana to the new bucket; build the Simulation Health, Network Congestion, and Delay Analytics dashboards (15) against it.
1. Add the downsampling tasks and confirm retention actually prunes raw data on schedule — test this before trusting it in a long-running environment.
1. Wire the Train Timeline / live-map trail API in the Railway Operations Service to read from InfluxDB range queries.


---


# Page 19: 14 · Simulation Control Center (UI/UX)

# 14 · Simulation Control Center (UI/UX)

> 🎨 Theme aligned with existing RailConnect: deep dark blue + navy + electric blue accents, clean neutral surfaces, semantic operational colors. Avoid excessive visual effects — prioritize information density, clarity, real-time visibility, fast controls, operational confidence.


## Live Operations Dashboard layout

| **Region** | **Shows** |
| --- | --- |
| Top bar | Simulation status, current simulation time, speed, active scenario, system health |
| Left panel | Train filters: All / Running / Delayed / Held / Sidelined / Arriving / Departing / Completed |
| Center | Live railway map: tracks, stations, junctions, trains, direction, status, delays, congestion |
| Right panel | Selected train: number, name, current/next station, section, speed, scheduled vs. estimated arrival, delay, platform, priority, status |
| Bottom | Live event stream (e.g. `10:15:04 Train 12951 entered section S-104`) |

## Map technology

> 🗺️ For simulation visualization, prioritize **performance, custom railway visualization, and real-time rendering** over geographic fidelity. A custom SVG/canvas map is the recommended default; reach for Mapbox/Leaflet only if real-world geographic accuracy becomes a hard requirement.

Note : I think instead if using a Map we can directly show a running train in a single straight path with all the in between stations like we have in Where is My Train app so it would be easy and good looking, also user will be able to understand easily if provide this type of interface smoothly. 


## Train detail: scheduled vs. actual, side by side

| Station | Scheduled | Actual | Diff |
| --- | --- | --- | --- |
| Departure | 06:00 | 06:07 | +7 |
| Station B | 06:45 | 06:51 | +6 |
| Station C | 07:15 | 07:23 | +8 |

## Required pages (grouped)

<details><summary>Operations & monitoring (7)</summary>

    Simulation Overview · Live Operations Dashboard · Railway Network Map · Train Monitoring · Train Live Details · Train Timeline · Station Operations


</details>

<details><summary>Dispatch & control (5)</summary>

    Delay Management · Conflict Management · Dispatch Center · Platform Management · Track Occupancy


</details>

<details><summary>Generation (4)</summary>

    Generation Dashboard · Generation Configuration · Generation Preview · Generation Job History


</details>

<details><summary>Scenarios & AI (5)</summary>

    Simulation Scenarios · Scenario Builder · AI Operations Center · AI Recommendation Queue · AI Decision Details


</details>

<details><summary>Replay & system (9)</summary>

    Simulation Event Explorer · Event Replay · Simulation Snapshots · System Health · Performance Metrics · Audit Logs · Configuration · Feature Flags · Simulation Control Center (master controls)


</details>


## Interaction model

Click train → inspect. Click station → congestion. Click track → occupancy. Click conflict → conflict graph. Click delay → propagation trace. Click AI recommendation → reasoning. Click event → source/state. Click timeline → replay from that point.


## Simulation controls

<details><summary>Start · ⏸ Pause · ▶ Resume · ⏹ Stop · ↻ Reset, speed selector (1x–60x), simulation date/time, scenario selector, **emergency stop**. All dangerous operations require confirmation + permission.</summary>


</details>


## AI Operations Center

Shows current situation, detected anomalies, recommendations with confidence, affected trains, expected impact, and a **concise reasoning summary** — never raw chain-of-thought. Actions: Approve, Reject, Simulate, Compare alternatives.


## Access control on this UI

> 🔐 Every control on this dashboard is ADMIN/OPERATIONS-permissioned (`SIMULATION_VIEW`, `SIMULATION_START`, `TRAIN_HOLD`, `AI_RECOMMENDATION_APPROVE`, etc. — see 15). None of it is ever exposed to a normal customer-facing session.

    Also allow user with ROLEs ROLE_RAILCONNECT_ADMIN, ROLE_RAILCONNECT_SIMULATION_VIEW, ROLE_RAILCONNECT_SIMULATION_EDIT etc.

you can create a similar type of roles and permissions for users to access it.



---


# Page 20: 15 · Security, Observability & Testing

# 15 · Security, Observability & Testing


## Security — admin-only surface

Permissions: `SIMULATION_VIEW, SIMULATION_START, SIMULATION_STOP, SIMULATION_GENERATE, TRAIN_HOLD, TRAIN_RELEASE, TRAIN_PRIORITY_CHANGE, SIMULATION_SCENARIO_MANAGE, AI_RECOMMENDATION_APPROVE`. Never exposed to normal customers — this is operator/admin surface only.


## Audit logging

Every train generation, schedule change, delay injection, priority change, hold/release, platform change, simulation change, AI recommendation/action, and admin command is audited with `actor, action, target, beforeState, afterState, timestamp, correlationId, simulationId, reason`.


## Observability

| **Metric family** | **Examples** |
| --- | --- |
| Fleet state | trains.running, trains.delayed, trains.held, trains.completed, trains.cancelled |
| Network | active.conflicts, platform.occupancy, track.occupancy |
| Delay | average.delay, max.delay, delay.propagation |
| Dispatch & AI | dispatch.decisions, ai.recommendations, ai.actions |
| Engine health | simulation.tick.duration, simulation.processing.lag, event.processing.lag, generation.duration |
Grafana dashboards: Simulation Health, Train Operations, Network Congestion, Delay Analytics, AI Operations, Generation Jobs, Kafka Health — extends the existing Observability Service rather than standing up a second monitoring stack.

> ⏱️ **Simulation lag** is the health signal unique to this system: if simulation time is 10:15:00 but the engine has only processed up to 10:14:45, the simulation is falling behind real time. Expose `simulationLag` explicitly and alert on it.


## Failure handling & multi-instance safety

Design for recovery from: engine crash, Kafka outage, Redis outage, DB outage, WebSocket outage, AI provider outage, solver failure, generation job failure, worker failure — **never** creating duplicate train operations after a restart. Only one simulation engine instance should own a given simulation's clock at a time — use leader election / distributed locking to prevent two nodes independently advancing the same clock.


## Concurrency

Race condition example: an admin holds Train B at the same moment the AI releases it. Resolve deterministically with optimistic locking + version numbers + command validation + idempotency — not "last write wins" by accident.


## Testing strategy

Unit · Integration · Contract · Component · Simulation · Property-based · Load · Chaos · End-to-end.

> 🧪 **Property-based testing carries the most weight here.** Generate random railway networks/schedules and verify invariants: a track section never has two incompatible trains · a train is never at two stations at once · arrival never precedes departure · a held train never moves · a completed train never returns to RUNNING · a platform never has incompatible simultaneous operations.


## Performance targets to design against

10,000 trains · 100,000 route segments · 1,000 stations · 50,000 concurrent train state updates. Load profiles: Small (100 trains), Medium (1,000), Large (10,000), Stress (50,000+) — as configuration profiles, not hardcoded scale.



---


# Page 21: 16 · Implementation Roadmap & LLD

# 16 · Implementation Roadmap & LLD

> 🧭 Build foundations before intelligence. Phases 1–6 (deterministic engine) come before Phase 7 (AI) — there is nothing for the AI to advise on until the simulation itself is trustworthy. This page is both the phased roadmap **and** the LLD: every class below is scoped to a phase, so "what do I build next" and "what does it look like inside" live in one place.


## Phased roadmap

| **Phase** | **Delivers** | **LLD section** |
| --- | --- | --- |
| 1 | Domain model: railway network, train templates, train master, train operation, coach/seat model | §A |
| 2 | Train generation engine: timetable generation, conflict detection, generation jobs | §B |
| 3 | Simulation clock, train runtime state, track occupancy, station operations, platform allocation | §C |
| 4 | Delay engine, priority engine, dispatcher, conflict resolution, siding simulation | §D |
| 5 | Kafka events, live projection, WebSocket, live dashboard | §F |
| 6 | Simulation scenarios, snapshots, replay, deterministic seeds | §C.7 |
| 7 | Spring AI: severity/autonomy, tool calling, RAG on Qdrant, cold-start seeding, AI audit | §E |
| 8 | Optimization, advanced conflict resolution, predictive delay, network-wide optimization | §B.6 |
| 9 | Performance, load testing, chaos testing, Kubernetes, observability hardening | §F, 15 |

## Maven dependencies

> 📦 Core Spring Boot/Cloud/Kafka/Redis/Postgres dependencies are unchanged from the base RailConnect stack. Listed below are the dependencies **specific to this simulation platform** — including the six confirmed for AI/RAG/local-dev.

```xml
<!-- Core reactive/web + persistence (as in the base platform) -->
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-redis</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-websocket</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
<dependency><groupId>org.springframework.kafka</groupId><artifactId>spring-kafka</artifactId></dependency>
<dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>

<!-- Simulation-specific: scheduling / optimization -->
<dependency><groupId>com.google.ortools</groupId><artifactId>ortools-java</artifactId></dependency>

<!-- Time-series (20) -->
<dependency><groupId>com.influxdb</groupId><artifactId>influxdb-client-java</artifactId></dependency>

<!-- Spring AI core + chosen model provider -->
<dependency><groupId>org.springframework.ai</groupId><artifactId>spring-ai-starter-model-openai</artifactId></dependency>

<!-- Confirmed for RAG / Qdrant / semantic cache / local dev (21) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-docker-compose</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-spring-boot-docker-compose</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-redis-semantic-cache</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-rag</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-vector-store-qdrant</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-tika-document-reader</artifactId>
</dependency>

<!-- Testing -->
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>kafka</artifactId><scope>test</scope></dependency>
<dependency><groupId>net.jqwik</groupId><artifactId>jqwik</artifactId><scope>test</scope></dependency>
```

> 💡 `spring-boot-docker-compose` + `spring-ai-spring-boot-docker-compose` are `optional`/`runtime`-only: they auto-start a local `docker-compose.yml` (Postgres, Redis, Kafka, Qdrant, InfluxDB) when you run the app locally, and are simply absent from the production artifact's active behavior — Kubernetes owns container lifecycle there (15/16 §F.5).


## Project structure

```javascript
simulation-service/
├── api/                    § G — REST controllers, DTOs
├── domain/                 § A — pure business rules, no framework leakage
│   ├── train/
│   ├── station/
│   ├── track/
│   ├── platform/
│   └── network/
├── scheduling/              § B — Simulation A (generation-time)
│   ├── generator/
│   ├── template/
│   ├── timetable/
│   ├── validator/
│   ├── optimizer/
│   └── conflict/
├── simulation/               § C — Simulation B (the ticking engine)
│   ├── clock/
│   ├── engine/
│   ├── state/
│   ├── delay/
│   ├── position/
│   └── snapshot/
├── dispatch/                 § D — real-time operational brain
│   ├── rules/
│   ├── priority/
│   └── actions/
├── ai/                       § E — advisory only, calls dispatch/scheduling through the same validated command path as everything else
│   ├── agent/
│   ├── tools/
│   ├── policy/
│   ├── rag/
│   └── audit/
├── infrastructure/            § F
│   ├── persistence/
│   ├── kafka/
│   ├── redis/
│   ├── influx/
│   ├── websocket/
│   └── vectorstore/
└── config/                    § H
```


## Configuration surface (centralized, never hardcoded)

`simulation.clock.mode` · `simulation.clock.speed` · `simulation.tick.interval` · `simulation.generation.enabled` · `simulation.generation.horizon` · `simulation.delay.enabled` · `simulation.delay.distribution` · `simulation.dispatch.enabled` · `simulation.ai.enabled` · `simulation.ai.mode` (`MANUAL`/`AUTOPILOT`, 19) · `simulation.ai.emergency-pause` (10) · `simulation.ai.severity.thresholds.*` · `simulation.conflict.strategy` · `simulation.rag.qdrant.collection` · `simulation.rag.cold-start.enabled` (§E.6) · `simulation.influx.bucket` (20)


---


# § A — Domain Model (Phase 1)

> 📐 Pure Java/Kotlin objects, JPA-annotated, zero framework logic beyond persistence mapping. Everything else in the system depends on these; these depend on nothing else in the app.

```java
// domain/train/Train.java — the logical train (master), per 05
@Entity
class Train {
    TrainId id;
    String trainNumber;          // e.g. "12951"
    String name;                 // "Mumbai Rajdhani"
    TrainType type;               // RAJDHANI, SHATABDI, SUPERFAST, EXPRESS, REGIONAL, INTERCITY, PASSENGER
    TemplateId templateId;        // FK -> TrainTemplate
    StationId sourceStationId;
    StationId destinationStationId;
    RouteId routeId;
    Set<DayOfWeek> runningDays;
    int priority;                 // 1 (highest) .. 6, see 06
    boolean active;
}

// domain/train/TrainTemplate.java — per 08
@Entity
class TrainTemplate {
    TemplateId id;
    String name;                  // "Rajdhani Template"
    CoachCompositionRule coachCompositionRule;   // see B.4
    double avgSpeedKmh;
    double maxSpeedKmh;
    Duration typicalHaltDuration;
    int defaultPriority;
    OperatingPattern operatingPattern;
}

// domain/train/TrainOperation.java — one simulated journey, per 05
@Entity
class TrainOperation {
    TrainOperationId id;
    TrainId trainId;
    LocalDate journeyDate;
    SimulationId simulationId;
    TrainLifecycleState state;    // see C.2 state machine
    int currentPriority;          // may diverge from Train.priority at runtime (08)
    Instant actualDepartureTime;
    Instant actualArrivalTime;
    long version;                 // optimistic locking, see D.5 concurrency

    // behavior — the aggregate root enforces its own invariants
    void transitionTo(TrainLifecycleState next) {
        if (!state.canTransitionTo(next)) throw new IllegalStateTransitionException(state, next);
        state = next;
    }
}

// domain/train/TrainLifecycleState.java — enum-driven state machine, per 07
enum TrainLifecycleState {
    SCHEDULED, READY, BOARDING, DEPARTED, RUNNING, APPROACHING_STATION,
    ARRIVED, DWELLING, ARRIVED_DESTINATION, COMPLETED,
    DELAYED, HELD, SIDELINED, DIVERTED, CANCELLED, TERMINATED, EMERGENCY;

    boolean canTransitionTo(TrainLifecycleState next) {
        return TRANSITION_TABLE.get(this).contains(next); // static adjacency map, unit-tested exhaustively (15 §property-based)
    }
}

// domain/network/Station.java, Junction.java, Platform.java
@Entity class Station { StationId id; String code; String name; List<PlatformId> platformIds; }
@Entity class Platform { PlatformId id; StationId stationId; String label; int capacity; }
@Entity class Junction { JunctionId id; String name; Set<TrackSectionId> connectedSections; }

// domain/network/TrackSection.java — an edge in the railway graph, per 12
@Entity
class TrackSection {
    TrackSectionId id;
    StationId fromStationId;
    StationId toStationId;
    double distanceKm;
    Duration minHeadway;
    double maxSpeedKmh;
    TrackType trackType;          // SINGLE, DOUBLE, ELECTRIFIED, ...
    Direction direction;
    int capacity;
}

// domain/network/RailwayNetworkGraph.java — in-memory graph built from Station/Junction/TrackSection
class RailwayNetworkGraph {
    Map<StationId, List<TrackSectionId>> adjacency;

    List<TrackSectionId> shortestPath(StationId from, StationId to) { /* Dijkstra over distanceKm */ }
    boolean isValidRoute(List<StationId> stops) { /* every consecutive pair has a TrackSection */ }
}

// domain/train/Coach.java, Seat.java — per 10
@Entity class Coach { CoachId id; TrainOperationId trainOperationId; CoachType type; int sequenceNumber; int capacity; }
@Entity class Seat { SeatId id; CoachId coachId; String seatNumber; BerthType berthType; SeatStatus status; }
```


---


# § B — Scheduling / Generation Engine (Phase 2)

> 🛤️ Simulation A. Runs as a scheduled, idempotent job (Spring Batch where restartability/partitioning earns it — see B.7). Never called from the hot request path.


## B.1 Orchestrator

```java
// scheduling/generator/TrainGenerationJob.java
@Component
class TrainGenerationJob {
    GenerationHorizonCalculator horizonCalculator;
    TemplateRepository templateRepository;
    RailwayNetworkGraph network;
    RouteGenerator routeGenerator;
    TimetableCalculator timetableCalculator;
    CoachComposer coachComposer;
    SeatGenerator seatGenerator;
    ConflictValidator conflictValidator;
    ConflictResolver conflictResolver;
    GenerationRunRepository runRepository;
    TrainOperationRepository operationRepository;
    KafkaEventPublisher eventPublisher;

    @Scheduled(cron = "${simulation.generation.cron}")
    GenerationRun run(GenerationMode mode /* ON, DRY_RUN */) {
        GenerationRun genRun = GenerationRun.start(mode, seed = config.seed);
        DateRange horizon = horizonCalculator.requiredHorizon(today(), config.horizonDays);
        // idempotency: only generate operations that don't already exist for (trainId, journeyDate, simulationId)
        List<CandidateOperation> candidates = buildCandidates(horizon);
        for (CandidateOperation c : candidates) {
            if (operationRepository.existsFor(c.trainId(), c.journeyDate())) continue; // idempotent skip
            try {
                Route route = routeGenerator.resolve(c);
                Timetable timetable = timetableCalculator.calculate(route, c.template());
                List<Coach> coaches = coachComposer.compose(c.train(), c.template(), route);
                List<Seat> seats = seatGenerator.generateDeterministic(coaches, seed = config.seed);

                List<Conflict> conflicts = conflictValidator.validate(c, timetable, route);
                if (!conflicts.isEmpty()) {
                    ResolutionResult resolved = conflictResolver.resolve(c, timetable, conflicts);
                    if (resolved.rejected()) { genRun.recordRejected(c, resolved.reason()); continue; }
                    timetable = resolved.timetable();
                }
                if (mode == DRY_RUN) { genRun.recordPreview(c, timetable, coaches); continue; }

                TrainOperation op = persistAll(c, route, timetable, coaches, seats);
                eventPublisher.publish(new TrainScheduled(op));
                genRun.recordGenerated(op);
            } catch (GenerationException e) { genRun.recordFailed(c, e); }
        }
        runRepository.save(genRun.complete());
        return genRun;
    }
}
```


## B.2 Route & timetable

```java
// scheduling/timetable/TimetableCalculator.java
@Component
class TimetableCalculator {
    Timetable calculate(Route route, TrainTemplate template) {
        List<ScheduleStop> stops = new ArrayList<>();
        Instant t = route.baseDepartureTime();
        for (Leg leg : route.legs()) {                    // leg = one TrackSection hop
            Duration travel = travelTime(leg.distanceKm(), template.avgSpeedKmh(), leg.maxSpeedKmh());
            t = t.plus(travel);
            Duration dwell = leg.isTerminus() ? Duration.ZERO : template.typicalHaltDuration();
            stops.add(new ScheduleStop(leg.toStation(), arrival = t, departure = t.plus(dwell)));
            t = t.plus(dwell).plus(config.operationalBuffer());
        }
        return new Timetable(stops);
    }

    private Duration travelTime(double distanceKm, double avgSpeed, double sectionMaxSpeed) {
        double effectiveSpeed = Math.min(avgSpeed, sectionMaxSpeed);
        return Duration.ofMinutes((long)(distanceKm / effectiveSpeed * 60));
    }
}
```


## B.3 Conflict detection

```java
// scheduling/conflict/ConflictValidator.java
@Component
class ConflictValidator {
    List<Conflict> validate(CandidateOperation candidate, Timetable timetable, Route route) {
        List<Conflict> found = new ArrayList<>();
        found.addAll(checkTrackSectionOverlap(timetable, route));   // same section, overlapping interval
        found.addAll(checkPlatformOverlap(timetable));               // same platform, overlapping arrival/departure
        found.addAll(checkHeadway(timetable, route));                // min separation on shared sections
        found.addAll(checkJunctionOverlap(timetable, route));
        found.addAll(checkRollingStockReuse(candidate));              // same physical rake double-booked
        return found;
        // Note: the authoritative guard is the DB exclusion constraint (see F.1) — this validator
        // exists to fail fast and produce a *readable* conflict, not as the sole line of defense.
    }
}
```

```sql
-- infrastructure/persistence/migration — PostgreSQL EXCLUDE constraint, the real backstop
ALTER TABLE track_section_occupancy ADD CONSTRAINT no_overlapping_occupancy
  EXCLUDE USING gist (
    track_section_id WITH =,
    tstzrange(occupied_from, occupied_to) WITH &&
  );
```


## B.4 Coach & seat generation (deterministic)

```java
// scheduling/template/CoachComposer.java
@Component
class CoachComposer {
    List<Coach> compose(Train train, TrainTemplate template, Route route) {
        CoachCompositionRule rule = template.coachCompositionRule();
        int demandFactor = demandEstimator.estimate(route);          // input, not a random roll
        return rule.apply(train.type(), route.characteristics(), demandFactor);
        // rule.apply is pure: same (type, characteristics, demandFactor) -> same composition, always
    }
}

// scheduling/generator/SeatGenerator.java
@Component
class SeatGenerator {
    List<Seat> generateDeterministic(List<Coach> coaches, long seed) {
        List<Seat> seats = new ArrayList<>();
        for (Coach c : coaches) {
            Random rng = new Random(seed ^ c.id().hashCode());       // deterministic per-coach, reproducible
            BerthLayout layout = BerthLayout.forCoachType(c.type()); // fixed layout table, e.g. §10 in the requirements doc
            seats.addAll(layout.instantiate(c.id(), rng));
        }
        return seats;
        // Regenerating the same coach ID with the same seed always yields the same seat layout (per 08 requirement).
    }
}
```


## B.5 Conflict resolution (priority-ordered, never a silent delete)

```java
// scheduling/conflict/ConflictResolver.java
@Component
class ConflictResolver {
    ResolutionResult resolve(CandidateOperation c, Timetable timetable, List<Conflict> conflicts) {
        for (ResolutionStrategy strategy : List.of(
                new ShiftDeparture(), new ShiftArrival(), new ChangePlatform(),
                new ChangeRoute(), new ChangeHaltDuration(), new ChangePriority(),
                new UseAlternateTrack(), new UseSiding())) {
            Optional<Timetable> candidate = strategy.attempt(timetable, conflicts, c.priority());
            if (candidate.isPresent() && conflictValidator.validate(c, candidate.get(), c.route()).isEmpty()) {
                return ResolutionResult.resolved(candidate.get(), strategy.name());
            }
        }
        return ResolutionResult.rejected("No viable resolution within configured strategies");
    }
}
```


## B.6 Optimization boundary (Phase 8, OR-Tools)

```java
// scheduling/optimizer/TimetableOptimizer.java — kept architecturally separate from execution
interface TimetableOptimizer {
    OptimizedSchedule optimize(List<CandidateOperation> candidates, RailwayNetworkGraph network);
}
@Component
class CpSatTimetableOptimizer implements TimetableOptimizer {
    // Wraps Google OR-Tools CP-SAT: variables = start times per operation per section,
    // constraints = headway/platform/junction non-overlap, objective = minimize total shift from ideal schedule.
    // Used only for large batch generation where multiple valid solutions exist and the *best* one matters (06) —
    // NOT used for real-time dispatch decisions (that's § D, which must respond in milliseconds, not solve an ILP).
}
```


## B.7 Spring Batch — where it's justified, not just used

```java
// scheduling/generator/GenerationBatchConfig.java
@Configuration
class GenerationBatchConfig {
    @Bean
    Job trainGenerationBatchJob(JobRepository repo, Step generateStep) {
        return new JobBuilder("trainGeneration", repo).start(generateStep).build();
        // Justified here specifically: partitioned Step per route lets 10,000-train-scale
        // generation runs (§83 in the requirements doc) parallelize and restart from the last
        // committed chunk after a failure, instead of re-running the whole job from zero.
        // For a small dev/demo dataset, TrainGenerationJob above (plain @Scheduled) is sufficient —
        // don't wire Spring Batch until the horizon/train-count actually needs restartability.
    }
}
```


---


# § C — Simulation Engine Core (Phases 3, 6)

> ⏱️ Simulation B. One ticking engine per active simulation. Internally composed of focused single-responsibility components (07/08) — never one giant `SimulationService`.


## C.1 Clock

```java
// simulation/clock/SimulationClock.java
interface SimulationClock {
    Instant getSimulationTime();
    double getSpeed();                 // 1x .. 60x, see 07
    ClockMode getMode();               // REAL_TIME, ACCELERATED
    void pause();
    void resume();
    void setSpeed(double factor);
    void advance(Duration by);         // used by ACCELERATED mode's internal ticker
    void reset(Instant to);
}

@Component
class DefaultSimulationClock implements SimulationClock {
    volatile Instant simulationTime;
    volatile double speed = 1.0;
    volatile boolean paused;
    Instant wallClockAnchor;
    Instant simulationAnchor;

    public Instant getSimulationTime() {
        if (paused) return simulationTime;
        Duration elapsedWall = Duration.between(wallClockAnchor, Instant.now());
        return simulationAnchor.plus(elapsedWall.multipliedBy((long)speed)); // REAL_TIME: speed=1.0 behaves as true wall-clock
    }
}
```


## C.2 Engine orchestration & tick loop

```java
// simulation/engine/SimulationEngine.java
@Component
class SimulationEngine {
    SimulationClock clock;
    TrainRuntimeManager trainRuntimeManager;
    PositionEngine positionEngine;
    DelayEngine delayEngine;
    ConflictEngine conflictEngine;
    Dispatcher dispatcher;               // § D
    SnapshotManager snapshotManager;
    EventPublisher eventPublisher;

    @Scheduled(fixedDelayString = "${simulation.tick.interval}")
    void tick() {
        Instant now = clock.getSimulationTime();
        long tickStart = System.nanoTime();

        for (TrainOperation op : trainRuntimeManager.activeOperations()) {
            positionEngine.advance(op, now);              // C.4
            if (positionEngine.hasArrivedAtNextStation(op)) {
                stationArrivalSequence(op, now);            // C.5 dwell simulation
            }
        }
        List<Conflict> conflicts = conflictEngine.detectActive(now);   // C.6
        dispatcher.resolve(conflicts, now);                              // § D

        if (shouldSnapshot(now)) snapshotManager.capture(currentState()); // C.7

        recordEngineHealth(tickStart, now);                // simulationLagMs metric, see 15
    }
}
```


## C.3 Train runtime state

```java
// simulation/state/TrainRuntimeManager.java
@Component
class TrainRuntimeManager {
    Map<TrainOperationId, TrainRuntimeState> activeState; // Redis-backed (20), hot lookup

    TrainRuntimeState get(TrainOperationId id) { return activeState.get(id); }
    void transition(TrainOperationId id, TrainLifecycleState next) {
        TrainRuntimeState s = activeState.get(id);
        s.trainOperation().transitionTo(next);              // domain invariant enforced here (§A)
        activeState.put(id, s);
        eventPublisher.publish(lifecycleEventFor(next, id)); // TrainDeparted, TrainArrived, ... (11)
    }
}

// simulation/state/TrainRuntimeState.java — the mutable runtime projection, distinct from the persisted TrainOperation
class TrainRuntimeState {
    TrainOperation trainOperation;
    TrackSectionId currentSection;
    double percentThroughSection;
    double currentSpeedKmh;
    int delayMinutes;
    PlatformId currentPlatform;
    int currentPriority;
}
```


## C.4 Position & speed model

```java
// simulation/position/PositionEngine.java
@Component
class PositionEngine {
    void advance(TrainOperation op, Instant now) {
        TrainRuntimeState state = runtimeManager.get(op.id());
        TrackSection section = state.currentSection();
        SpeedProfile profile = speedProfileFor(op, section);   // accel / cruise / decel phases

        double elapsedSeconds = Duration.between(state.lastTickTime(), now).toSeconds();
        double newSpeed = profile.speedAt(state.percentThroughSection());
        double distanceCovered = newSpeed * elapsedSeconds / 3600.0; // km
        double newPercent = state.percentThroughSection() + (distanceCovered / section.distanceKm());

        state.update(currentSpeedKmh = newSpeed, percentThroughSection = clamp(newPercent, 0, 1));
        telemetryWriter.writePosition(op, state, now);          // dual-write to InfluxDB, § F.3 / 20
    }

    boolean hasArrivedAtNextStation(TrainOperation op) {
        return runtimeManager.get(op.id()).percentThroughSection() >= 1.0;
    }
}

// simulation/position/SpeedProfile.java
class SpeedProfile {
    double accelZoneFraction = 0.15, decelZoneFraction = 0.15;
    double maxSpeedKmh;

    double speedAt(double percentThroughSection) {
        if (percentThroughSection < accelZoneFraction) return maxSpeedKmh * (percentThroughSection / accelZoneFraction);
        if (percentThroughSection > 1 - decelZoneFraction) return maxSpeedKmh * ((1 - percentThroughSection) / decelZoneFraction);
        return maxSpeedKmh; // cruising
    }
}
```


## C.5 Station dwell simulation

```java
// simulation/engine/SimulationEngine.java (continued)
void stationArrivalSequence(TrainOperation op, Instant now) {
    trainRuntimeManager.transition(op.id(), ARRIVED);
    Platform platform = platformManager.assign(op, now);          // § D.4 if contested
    trainRuntimeManager.transition(op.id(), DWELLING);

    Duration scheduledDwell = op.timetable().dwellAt(op.currentStation());
    Duration actualDwell = delayEngine.actualDwell(op, scheduledDwell, now); // may exceed scheduled — that excess IS a delay (09)
    scheduleDeparture(op, now.plus(actualDwell));
}
```


## C.6 Delay engine

```java
// simulation/delay/DelayEngine.java
@Component
class DelayEngine {
    DelayDistribution distribution; // configurable, seeded (09)

    Duration actualDwell(TrainOperation op, Duration scheduled, Instant now) {
        DelaySample sample = distribution.sample(seedFor(op, now)); // reproducible given the same seed
        if (sample.minutes() == 0) return scheduled;
        DelayEvent event = new DelayEvent(op.id(), sample.cause(), now, sample.minutes(), currentSection(op), sample.severity());
        delayRepository.save(event);
        propagate(event); // C.6.1
        eventPublisher.publish(new TrainDelayed(op.id(), sample.minutes(), sample.cause()));
        return scheduled.plus(Duration.ofMinutes(sample.minutes()));
    }

    // C.6.1 — propagation: primary -> secondary -> cascading, per 09
    void propagate(DelayEvent primary) {
        List<TrainOperation> downstream = conflictEngine.trainsSharingUpcomingResource(primary.affectedSection());
        for (TrainOperation other : downstream) {
            int inheritedDelay = estimateInheritedDelay(primary, other);
            if (inheritedDelay > 0) {
                DelayEvent secondary = DelayEvent.causedBy(primary, other.id(), inheritedDelay);
                delayRepository.save(secondary);
                eventPublisher.publish(new TrainDelayed(other.id(), inheritedDelay, "CASCADED:" + primary.id()));
                // recursion is bounded by a max-hop config to avoid unbounded cascades in dense networks
            }
        }
    }
}
```


## C.7 Snapshots & replay

```java
// simulation/snapshot/SnapshotManager.java
@Component
class SnapshotManager {
    @Scheduled(fixedRateString = "${simulation.snapshot.interval:30s}")
    void capture(SimulationId id) {
        SimulationSnapshot snap = new SimulationSnapshot(
            id, clock.getSimulationTime(),
            trainRuntimeManager.allStates(), trackManager.allOccupancy(),
            platformManager.allOccupancy(), stationManager.allState(),
            delayRepository.activeDelays(id), conflictEngine.activeConflicts(id)
        );
        snapshotRepository.save(snap);
    }

    ReplaySession replayFrom(SimulationId id, Instant fromTime) {
        SimulationSnapshot base = snapshotRepository.nearestBefore(id, fromTime);
        List<DomainEvent> eventsSince = eventStore.since(id, base.capturedAt());
        return new ReplaySession(base, eventsSince); // caller steps through eventsSince to reconstruct state at any point
    }
}
```


---


# § D — Dispatch Engine (Phase 4)

> 🚦 The real-time operational brain (08). Every state-changing operation is an explicit `Command`, never a direct field mutation from outside this package.


## D.1 Dispatcher orchestration

```java
// dispatch/Dispatcher.java
@Component
class Dispatcher {
    PriorityEngine priorityEngine;
    JunctionArbiter junctionArbiter;
    HeadwayValidator headwayValidator;
    PlatformManager platformManager;
    CommandBus commandBus;

    void resolve(List<Conflict> conflicts, Instant now) {
        for (Conflict c : conflicts) {
            DispatchDecision decision = switch (c.type()) {
                case TRACK_OVERLAP, HEADWAY_VIOLATION -> priorityEngine.decide(c);
                case JUNCTION_CONTENTION -> junctionArbiter.arbitrate(c);
                case PLATFORM_OVERLAP -> platformManager.reassign(c);
            };
            commandBus.dispatch(decision.toCommand());   // HoldTrainCommand, ReleaseTrainCommand, ...
            eventPublisher.publish(new DispatchDecisionRecorded(c, decision));
        }
    }
}
```


## D.2 Priority engine (deterministic, per 06/08)

```java
// dispatch/priority/PriorityEngine.java
@Component
class PriorityEngine {
    DispatchDecision decide(Conflict conflict) {
        TrainOperation a = conflict.trainA(), b = conflict.trainB();
        TrainOperation winner = a.currentPriority() <= b.currentPriority() ? a : b; // lower number = higher priority (06)
        TrainOperation loser = winner == a ? b : a;

        HoldOption hold = new HoldOption(loser, requiredHoldDuration(conflict));
        SidingOption siding = sidingAvailable(loser, conflict) ? new SidingOption(loser, nearestSiding(loser)) : null;

        return (siding != null && hold.duration().compareTo(config.maxAcceptableHold()) > 0)
            ? DispatchDecision.sideline(loser, siding)
            : DispatchDecision.hold(loser, hold.duration());
        // Deterministic: identical (a.priority, b.priority, conflict) always yields the same decision — required for replay (15 §property tests).
    }
}
```


## D.3 Junction arbitration

```java
// dispatch/priority/JunctionArbiter.java
@Component
class JunctionArbiter {
    DispatchDecision arbitrate(Conflict conflict) {
        Junction j = conflict.junction();
        if (junctionLockManager.tryReserve(j.id(), conflict.trainA().id())) {
            return DispatchDecision.proceed(conflict.trainA());
        }
        return DispatchDecision.hold(conflict.trainB(), estimatedClearanceTime(j));
        // Reservation released explicitly on TrainDepartedSection for that junction — see F.2 event consumer.
    }
}
```


## D.4 Platform manager

```java
// dispatch/actions/PlatformManager.java
@Component
class PlatformManager {
    Platform assign(TrainOperation op, Instant now) {
        Station station = op.currentStation();
        Optional<Platform> preferred = platformPreference(op, station);
        Platform chosen = preferred.filter(p -> isFree(p, now)).orElseGet(() -> nextFreePlatform(station, now));
        occupancyRepository.reserve(chosen.id(), op.id(), now, estimatedDeparture(op));
        eventPublisher.publish(new PlatformAssigned(op.id(), chosen.id()));
        return chosen;
    }
}
```


## D.5 Command model & concurrency safety

```java
// dispatch/actions/Command.java — every state change is one of these, never a raw setter call
sealed interface Command permits HoldTrainCommand, ReleaseTrainCommand, AssignPlatformCommand,
        ChangePriorityCommand, InjectDelayCommand, ResolveConflictCommand {}

// dispatch/actions/CommandBus.java
@Component
class CommandBus {
    void dispatch(Command cmd) {
        authorizationService.check(cmd.requiredPermission(), cmd.actor());     // human OR AI actor, same check (03/10)
        TrainOperation op = repository.findByIdForUpdate(cmd.targetId());      // optimistic lock via @Version (§A)
        try {
            CommandHandler<Command> handler = handlerRegistry.forType(cmd.getClass());
            handler.apply(op, cmd);
            repository.save(op);                                              // OptimisticLockException on concurrent conflict
        } catch (OptimisticLockException e) {
            throw new ConcurrentCommandConflictException(cmd, e);
            // e.g. an admin's HoldTrainCommand racing an AI's ReleaseTrainCommand (§75) — the loser retries
            // against fresh state rather than silently overwriting; CommandBus never merges two commands blindly.
        }
        auditService.record(cmd);
        eventPublisher.publish(cmd.toDomainEvent());
    }
}
```


---


# § E — AI, Autopilot & RAG (Phase 7)

> 🤖 Everything here is advisory. `AiToolRegistry`'s WRITE tools ultimately call the exact same `CommandBus` from § D.5 — the AI has no privileged code path around it.


## E.1 Decision proposal contract

```java
// ai/agent/DecisionProposal.java — strict structured output from the LLM, never free text parsed downstream
record DecisionProposal(
    String proposalId,
    ProposedActionType actionType,      // HOLD, RELEASE, ASSIGN_PLATFORM, CHANGE_PRIORITY, REROUTE, APPLY_DELAY
    TrainOperationId targetTrainId,
    Map<String, Object> actionParams,
    String rationale,
    List<CitedRecord> citedEvidence,    // from RAG (§E.5) — every claim traceable to a real record, per 21
    double aiConfidence
) {}
```


## E.2 Severity classification (19) — deterministic, not an LLM call

```java
// ai/policy/SeverityClassifier.java
@Component
class SeverityClassifier {
    Severity classify(DecisionProposal proposal, ClassificationInputs inputs) {
        int score = 0;
        score += inputs.affectedTrainCount() >= 5 ? 40 : inputs.affectedTrainCount() * 6;
        score += inputs.touchesSafetyCriticalResource() ? 35 : 0;    // junction / single-track section
        score += inputs.reversible() ? 0 : 25;
        score += inputs.deviationFromHistoricalNorm() > config.normThreshold() ? 15 : 0;
        score += inputs.aiConfidence() < config.lowConfidenceThreshold() ? 20 : 0; // low confidence escalates, never de-escalates

        Severity result = score >= 70 ? CRITICAL : score >= 45 ? HIGH : score >= 20 ? MEDIUM : LOW;
        auditService.recordClassification(proposal, inputs, result); // classifierInputs stored verbatim (19)
        return result;
        // Pure function of `inputs` — the AI proposal's own self-reported confidence is ONE input among several,
        // never the deciding factor, and this class never calls the LLM (anti-gaming safeguard, 19).
    }
}
```


## E.3 Autonomy policy & approval routing

```java
// ai/policy/AutonomyPolicyService.java
@Component
class AutonomyPolicyService {
    RoutingDecision route(DecisionProposal proposal, Severity severity, SimulationId simId) {
        if (emergencyPauseService.isPaused(simId)) return RoutingDecision.requireApproval("AI_PAUSED"); // 10
        AiMode mode = modeRepository.currentMode(simId); // MANUAL | AUTOPILOT

        boolean autoExecute = switch (mode) {
            case MANUAL    -> severity == MEDIUM || severity == LOW;
            case AUTOPILOT -> severity != CRITICAL;
        };
        return autoExecute ? RoutingDecision.autoExecute() : RoutingDecision.requireApproval(mode + ":" + severity);
        // Table-driven per the approval matrix in 19 — Critical is unreachable by autoExecute in either branch.
    }
}

// ai/policy/AutopilotHealthGuard.java
@Component
class AutopilotHealthGuard {
    @Scheduled(fixedRate = 60_000)
    void evaluate() {
        for (SimulationId simId : activeAutopilotSimulations()) {
            HealthSignals signals = metricsService.recentSignals(simId, window = Duration.ofMinutes(30));
            if (signals.overrideRate() > config.overrideRateThreshold()
                    || signals.avgDelayDelta() > config.delaySpikeThreshold()) {
                modeRepository.setMode(simId, MANUAL);
                eventPublisher.publish(new AIAutopilotDowngraded(simId, signals));
                notificationService.alertAdmins(simId, signals);
            }
        }
    }
}
```


## E.4 Approval workflow

```java
// ai/policy/ApprovalWorkflowService.java
@Component
class ApprovalWorkflowService {
    ApprovalRequest enqueue(DecisionProposal proposal, Severity severity, String reason) {
        ApprovalRequest req = ApprovalRequest.create(proposal, severity, reason, expiresAt = now().plus(config.approvalTtl()));
        approvalRepository.save(req);
        eventPublisher.publish(new AIActionQueuedForApproval(req));
        return req;
    }

    void approve(String requestId, UserId approver) {
        ApprovalRequest req = approvalRepository.findById(requestId);
        if (req.isExpired()) throw new StaleApprovalException(req);
        if (!currentStateStillValid(req.proposal())) {                 // re-check live state before executing (10)
            throw new StaleStateException(req);
        }
        commandBus.dispatch(req.proposal().toCommand());                // § D.5 — same path as any manual admin action
        auditService.recordApproval(req, approver);
    }
}
```


## E.5 RAG on Qdrant

```java
// ai/rag/QdrantCollectionInitializer.java
@Component
class QdrantCollectionInitializer implements ApplicationRunner {
    public void run(ApplicationArguments args) {
        if (!qdrantClient.collectionExists(COLLECTION)) {
            qdrantClient.createCollection(COLLECTION, vectorSize = embeddingModel.dimensions(), distance = COSINE);
        }
    }
}

// ai/rag/EmbeddingIngestionService.java — driven by Kafka events (11), never a nightly batch
@Component
class EmbeddingIngestionService {
    @KafkaListener(topics = {"simulation.audit.events", "train.lifecycle.events"})
    void onEvent(DomainEvent event) {
        if (!isIngestible(event)) return;
        String summary = summarizer.summarize(event);                    // Spring AI ChatClient, short deterministic prompt
        List<TextChunk> chunks = chunker.chunk(summary, maxTokens = 300);
        for (TextChunk chunk : chunks) {
            float[] vector = embeddingModel.embed(chunk.text());
            vectorStore.add(new Document(chunk.text(), Map.of(
                "sourceType", event.sourceType(), "sourceId", event.id(),
                "trainId", event.trainId(), "stationId", event.stationId(),
                "severity", event.severity(), "outcome", event.outcome(),
                "rbacScope", event.rbacScope(), "createdAt", event.occurredAt()
            )));
        }
    }
}

// ai/rag/DocumentIngestionService.java — for non-event sources (policies, ADRs, station notes), per 21
@Component
class DocumentIngestionService {
    TikaDocumentReader tikaReader; // spring-ai-tika-document-reader

    void ingest(Resource policyDoc, Map<String, Object> metadata) {
        List<Document> docs = tikaReader.read(policyDoc);
        vectorStore.accept(chunker.chunk(docs).stream().peek(d -> d.getMetadata().putAll(metadata)).toList());
    }
}

// ai/rag/OperationalMemoryRetriever.java
@Component
class OperationalMemoryRetriever {
    RetrievalAugmentationAdvisor advisor; // spring-ai-rag

    List<CitedRecord> retrieve(String situationDescription, RetrievalFilters filters) {
        SearchRequest request = SearchRequest.query(situationDescription)
            .withTopK(config.topK())
            .withFilterExpression(filters.toQdrantFilter()); // rbacScope, sectionId, trainType, severity, etc. (21)
        return vectorStore.similaritySearch(request).stream()
            .map(CitedRecord::fromDocument)                  // preserves sourceId for mandatory citation (21)
            .toList();
    }
}
```


## E.6 Cold-start seeding — the noted requirement

> 🌱 Directly addresses the noted requirement: the agent should not start with an empty semantic memory. This runs **before** the simulation engine accepts traffic, either as a one-off script or gated behind `simulation.rag.cold-start.enabled`.

```java
// ai/rag/RagColdStartRunner.java
@Component
@ConditionalOnProperty("simulation.rag.cold-start.enabled")
class RagColdStartRunner implements ApplicationRunner {
    HistoricalDataGenerator historicalDataGenerator; // synthesizes plausible past incidents/decisions
                                                       // from the same deterministic templates/seed as § B,
                                                       // OR replays real archived records if a prior environment exists
    DocumentIngestionService documentIngestionService;
    EmbeddingIngestionService embeddingIngestionService;

    public void run(ApplicationArguments args) {
        log.info("RAG cold start: generating and ingesting historical baseline before simulation start");
        List<SyntheticIncident> incidents = historicalDataGenerator.generatePastIncidents(
            count = config.coldStartIncidentCount(), seed = config.seed());
        incidents.forEach(embeddingIngestionService::ingestSynthetic);

        config.policyDocuments().forEach(doc ->
            documentIngestionService.ingest(doc, Map.of("sourceType", "POLICY")));

        log.info("RAG cold start complete: {} incidents, {} policy docs ingested", incidents.size(), config.policyDocuments().size());
    }
    // Ordered before SimulationEngine's own startup via @Order / a dedicated "bootstrap" Spring profile,
    // so the AI Agent has semantic memory available from the very first tick, not an empty index that
    // only starts filling up after the first real incident occurs.
}
```


## E.7 Tool registry (READ/WRITE separation enforced at the type level)

```java
// ai/tools/AiToolRegistry.java
@Component
class AiToolRegistry {
    // READ tools — pure queries, no CommandBus access, safe to expose broadly
    @Tool List<TrainStatus> getTrainStatus(String trainNumber) { ... }
    @Tool List<CitedRecord> searchOperationalHistory(String query, RetrievalFilters filters) { return retriever.retrieve(query, filters); }
    @Tool SimulationResult simulateAction(DecisionProposal proposal) { return dryRunEngine.simulate(proposal); } // never mutates real state

    // WRITE tools — every one is a thin wrapper that ultimately calls CommandBus (§D.5), nothing bypasses it
    @Tool ApprovalOutcome holdTrain(String trainOperationId, int minutes, String justification) {
        DecisionProposal p = DecisionProposal.hold(trainOperationId, minutes, justification);
        return decisionPipeline.submit(p); // -> SeverityClassifier -> AutonomyPolicyService -> CommandBus or ApprovalWorkflowService
    }
    @Tool ApprovalOutcome releaseTrain(String trainOperationId) { ... }
    @Tool ApprovalOutcome assignPlatform(String trainOperationId, String platformId) { ... }
    @Tool ApprovalOutcome changePriority(String trainOperationId, int newPriority) { ... }
    @Tool ApprovalOutcome rerouteTrain(String trainOperationId, String alternateRouteId) { ... }
    @Tool ApprovalOutcome applyOperationalDelay(String trainOperationId, int minutes, String cause) { ... }
}

// ai/agent/DecisionPipeline.java — the single funnel every WRITE tool goes through
@Component
class DecisionPipeline {
    ApprovalOutcome submit(DecisionProposal proposal) {
        ClassificationInputs inputs = inputsCollector.collect(proposal);
        Severity severity = severityClassifier.classify(proposal, inputs);
        RoutingDecision routing = autonomyPolicyService.route(proposal, severity, proposal.simulationId());
        if (routing.autoExecute()) {
            simulationValidator.validateOrThrow(proposal);              // rules/conflict/state validation, unchanged from 03
            commandBus.dispatch(proposal.toCommand());
            return ApprovalOutcome.autoExecuted(proposal, severity);
        }
        ApprovalRequest req = approvalWorkflowService.enqueue(proposal, severity, routing.reason());
        return ApprovalOutcome.pendingApproval(req);
    }
}
```


## E.8 Semantic cache

```java
// ai/agent/SemanticCacheConfig.java
@Configuration
class SemanticCacheConfig {
    @Bean
    Advisor semanticCacheAdvisor(RedisVectorStore cacheStore) {
        return SemanticCacheAdvisor.builder(cacheStore)          // spring-ai-redis-semantic-cache
            .similarityThreshold(0.95)                            // conservative — only near-duplicate situations hit cache
            .ttl(Duration.ofMinutes(10))                          // operational state moves fast; don't serve stale reasoning
            .build();
        // Sits in front of the ChatClient call in the AI Gateway (10) — a repeat of "Platform 3 dwell running long again"
        // skips a full LLM + Qdrant round-trip. Never applied to WRITE-tool execution itself, only to the reasoning step.
    }
}
```


## E.9 Audit

```java
// ai/audit/AiAuditService.java
@Component
class AiAuditService {
    void recordClassification(DecisionProposal p, ClassificationInputs inputs, Severity result) { ... }
    void recordApproval(ApprovalRequest req, UserId approver) { ... }
    void recordExecution(DecisionProposal p, Severity severity, boolean autoExecuted) {
        auditRepository.save(new AiDecisionAuditRecord(
            p.proposalId(), agentId, modelName, promptVersion, mode = currentMode(),
            severity, p.citedEvidence(), toolCallLog(), p, validationResult, simulationDryRunResult,
            autoExecuted, approverIfAny(), Instant.now(), p.simulationId()
        ));
        // Every field from the human approval contract (10) is populated whether or not a human was actually involved —
        // an auto-executed Low-severity hold is exactly as traceable as an approved Critical one.
    }
}
```


---


# § F — Infrastructure (Phases 3, 5, 9)


## F.1 Persistence

```java
// infrastructure/persistence/TrainOperationRepository.java
interface TrainOperationRepository extends JpaRepository<TrainOperation, TrainOperationId> {
    boolean existsFor(TrainId trainId, LocalDate journeyDate);           // idempotency check, § B.1
    @Lock(PESSIMISTIC_WRITE) Optional<TrainOperation> findByIdForUpdate(TrainOperationId id); // § D.5
}
// Track/Platform occupancy repositories back onto the EXCLUDE-constrained tables from § B.3 —
// the constraint is the backstop even if application-level validation has a bug.
```


## F.2 Kafka — publisher & topic-scoped consumers

```java
// infrastructure/kafka/KafkaEventPublisher.java
@Component
class KafkaEventPublisher {
    void publish(DomainEvent event) {
        String topic = topicFor(event.getClass());          // train.lifecycle.events, train.delay.events, ... (11)
        String key = event.aggregateId();                    // trainId / trackSectionId / stationId / junctionId — ordering (11 §42)
        kafkaTemplate.send(topic, key, envelope(event));
    }
}

// infrastructure/kafka/IdempotentConsumer.java — base class every listener extends
abstract class IdempotentConsumer<T extends DomainEvent> {
    @KafkaListener(topics = "#{topicName}")
    void onMessage(EventEnvelope<T> envelope) {
        if (processedEventRepository.alreadyProcessed(envelope.eventId())) return; // 11 §43
        handle(envelope.payload());
        processedEventRepository.markProcessed(envelope.eventId());
    }
    abstract void handle(T event);
}

// Junction release on TrainDepartedSection — example concrete consumer referenced in § D.3
@Component
class JunctionReleaseConsumer extends IdempotentConsumer<TrainDepartedSection> {
    void handle(TrainDepartedSection event) { junctionLockManager.release(event.junctionId(), event.trainId()); }
}
```


## F.3 InfluxDB writer (20)

```java
// infrastructure/influx/InfluxTelemetryWriter.java
@Component
class InfluxTelemetryWriter {
    BlockingQueue<Point> buffer = new LinkedBlockingQueue<>(10_000);

    void writePosition(TrainOperation op, TrainRuntimeState state, Instant now) {
        buffer.offer(Point.measurement("train_position")
            .addTag("trainNumber", op.trainNumber()).addTag("simulationId", op.simulationId().toString())
            .addField("lat", state.lat()).addField("lon", state.lon())
            .addField("speedKmh", state.currentSpeedKmh()).addField("delayMinutes", state.delayMinutes())
            .time(now, WRITE_PRECISION_MS));
        // Never blocks the caller (Position Engine, § C.4) — a background flusher batches from `buffer` on an interval.
    }

    @Scheduled(fixedRate = 2000)
    void flush() {
        List<Point> batch = drain(buffer, maxBatch = 500);
        if (!batch.isEmpty()) influxClient.writePoints(batch); // failures logged + retried, never propagated to the engine (20)
    }
}
```


## F.4 WebSocket live projection (12)

```java
// infrastructure/websocket/LiveProjectionGateway.java
@Component
class LiveProjectionGateway {
    @KafkaListener(topics = {"train.lifecycle.events", "train.position.events", "train.delay.events"})
    void onEvent(DomainEvent event) {
        CompactTrainUpdate update = projector.toCompact(event);       // full internal event -> small DTO, 12 §62
        messagingTemplate.convertAndSend("/topic/trains/" + update.trainNumber(), update);
    }
}
```


## F.5 Multi-instance safety (leader election)

```java
// infrastructure/persistence/SimulationOwnershipLock.java
@Component
class SimulationOwnershipLock {
    boolean tryAcquire(SimulationId id, String instanceId) {
        return redisTemplate.opsForValue().setIfAbsent("sim-owner:" + id, instanceId, Duration.ofSeconds(30));
        // Renewed on a heartbeat; SimulationEngine.tick() only runs if this instance currently holds the lock —
        // prevents two nodes independently advancing the same simulation clock (§74).
    }
}
```


---


# § G — API Layer (Phase 5)

```java
// api/SimulationController.java
@RestController @RequestMapping("/simulations")
class SimulationController {
    @PostMapping ResponseEntity<Simulation> create(@RequestBody CreateSimulationRequest req) { ... }
    @PostMapping("/{id}/start") ResponseEntity<Void> start(@PathVariable SimulationId id) { ... }
    @PostMapping("/{id}/pause") ResponseEntity<Void> pause(@PathVariable SimulationId id) { ... }
    @PatchMapping("/{id}/speed") ResponseEntity<Void> setSpeed(@PathVariable SimulationId id, @RequestBody SpeedRequest req) { ... }
}

// api/OperationsController.java
@RestController @RequestMapping("/operations")
class OperationsController {
    @GetMapping("/trains/{trainNumber}/live") ResponseEntity<LiveTrainView> live(@PathVariable String trainNumber) { ... }
    @PostMapping("/trains/{id}/hold") ResponseEntity<ApprovalOutcome> hold(@PathVariable String id, @RequestBody HoldRequest req) {
        return ResponseEntity.ok(decisionPipeline.submit(DecisionProposal.hold(id, req.minutes(), req.justification(), actor = HUMAN)));
        // Same DecisionPipeline (§E.7) an AI WRITE tool uses — human admin actions and AI proposals converge on one funnel.
    }
}

// api/AiController.java
@RestController @RequestMapping("/ai")
class AiController {
    @GetMapping("/recommendations") Page<ApprovalRequest> pending(Pageable pageable) { ... }
    @PostMapping("/recommendations/{id}/approve") ResponseEntity<Void> approve(@PathVariable String id, Principal approver) { ... }
    @PostMapping("/mode") ResponseEntity<Void> setMode(@RequestBody SetModeRequest req) { ... }         // 19
    @PostMapping("/emergency-pause") ResponseEntity<Void> emergencyPause(@RequestBody PauseRequest req) { ... } // 10
}
```


---


# § H — Configuration

```java
// config/SimulationProperties.java
@ConfigurationProperties(prefix = "simulation")
record SimulationProperties(
    ClockConfig clock,
    GenerationConfig generation,
    DelayConfig delay,
    ConflictConfig conflict,
    AiConfig ai,           // mode, emergencyPause, severity.thresholds.*
    RagConfig rag,          // qdrant.collection, coldStart.enabled, coldStart.incidentCount
    InfluxConfig influx
) {}
```


---


## Implementation order (ties the LLD above to the phased roadmap)

1. § A domain model + migrations (incl. the EXCLUDE constraint, § B.3) — Phase 1.
1. § B generation engine, proven against a small template set before scaling up — Phase 2.
1. § C.1–C.5 clock + engine + position + delay — Phase 3.
1. § C.6 delay propagation, § D dispatcher/priority/junction/platform — Phase 4.
1. § F.2–F.4 Kafka + WebSocket projection — Phase 5.
1. § C.7 snapshots/replay — Phase 6.
1. § E.1–E.4 severity/autonomy/approval (shadow mode first, per 19), then § E.5–E.6 RAG + Qdrant + cold-start seeding, then § E.7–E.9 tools/cache/audit — Phase 7.
1. § B.6 OR-Tools optimizer — Phase 8.
1. § F.5 leader election, load/chaos testing, Kubernetes manifests — Phase 9.


---


# Page 22: 17 · Architecture Decision Records (ADR-SIM)

# 17 · Architecture Decision Records (ADR-SIM)

> 📚 Each ADR below should get its own full write-up (context, decision, consequences) as the corresponding phase in the Roadmap lands. This page tracks the register and the direction each one leans, based on the analysis in the linked pages.

| **ID** | **Decision** | **Leaning** |
| --- | --- | --- |
| ADR-SIM-001 | Simulation service boundary | Dedicated Railway Operations Service (see 13) |
| ADR-SIM-002 | Simulation clock architecture | Central `SimulationClock` abstraction, 1x = real time, configurable multiplier (see 07) |
| ADR-SIM-003 | Rolling train generation | TODAY + N DAYS configurable horizon, idempotent daily job (see 04) |
| ADR-SIM-004 | Conflict resolution strategy | Priority-tiered, deterministic, ordered resolution actions before rejection (see 06) |
| ADR-SIM-005 | Track occupancy model | Explicit state machine (FREE/RESERVED/OCCUPIED/RELEASED/MAINTENANCE) + DB exclusion constraints (see 06, 08) |
| ADR-SIM-006 | Kafka event architecture | Extend existing conventions; partition by trainId/trackSectionId/stationId/junctionId (see 11) |
| ADR-SIM-007 | Real-time frontend communication | Projection layer + WebSocket/SSE, never raw internal events to clients (see 12) |
| ADR-SIM-008 | AI safety boundary | AI proposes, deterministic engine validates and executes (see 03, 10) |
| ADR-SIM-009 | Optimization engine | Rule engine + interval scheduling by default; OR-Tools CP-SAT for genuinely multi-solution problems only (see 06) |
| ADR-SIM-010 | Simulation persistence strategy | PostgreSQL as source of truth, Redis for hot runtime state only (see 12) |
| ADR-SIM-011 | Snapshot/replay strategy | Periodic snapshots (~30s) + Kafka event log; full event sourcing not adopted (see 07, 11) |
| ADR-SIM-012 | Deterministic simulation strategy | Seeded randomness throughout generation and delay simulation (see 04, 09) |


---


# Page 23: 18 · Success Criteria

# 18 · Success Criteria

> 🏁 The project is successful only if every item below is true — not "mostly true."


## Generation

- [ ] Future trains can be generated automatically
- [ ] Generation is idempotent
- [ ] The booking horizon automatically advances
- [ ] Coach composition is realistic
- [ ] Seats are generated correctly and deterministically
- [ ] Routes are valid against the railway network graph
- [ ] Timetables are internally consistent
- [ ] No impossible train conflicts are generated

## Real-time operations

- [ ] Track occupancy is managed correctly
- [ ] Platform occupancy is managed correctly
- [ ] Train priority works as configured
- [ ] Siding/holding works
- [ ] Delays feel realistic (not universal, not absent)
- [ ] Delays can propagate to other trains
- [ ] Simulation can run at 1x real time
- [ ] Simulation can run faster than real time
- [ ] Simulation can pause / resume / reset
- [ ] Every train has a live runtime state
- [ ] Train positions can be visualized
- [ ] Train events are streamed in real time

## Control & AI

- [ ] Admins can control simulations end to end
- [ ] Simulation runs are reproducible from a seed
- [ ] Simulations can be replayed
- [ ] AI can analyze the operational environment
- [ ] AI can recommend actions
- [ ] AI cannot bypass deterministic constraints, ever
- [ ] AI actions are fully auditable

## Platform integration

- [ ] Frontend receives live updates efficiently (no per-second polling)
- [ ] System survives restarts without corrupting state
- [ ] Duplicate events do not corrupt state
- [ ] System scales horizontally where appropriate
- [ ] The architecture integrates cleanly with existing RailConnect service boundaries



---

> 🗣️ The test that matters most: an operator asks *"Where is Train 12951 right now, and why is it delayed?"* and the system answers — location, speed, status, delay, cause, propagation trace, and the dispatcher's reasoning — without anyone needing to dig through logs.



---


# Page 24: 11.1 · Time-Series Data — InfluxDB for Operational Telemetry (draft)

# 11.1 · Time-Series Data — InfluxDB for Operational Telemetry (draft)

> 🧭 Extends 12 · APIs & Live WebSocket Contracts and the observability metrics in 15. Covers where high-frequency, time-stamped operational telemetry lives — as distinct from the authoritative state in PostgreSQL and the hot runtime state in Redis.


## What actually qualifies as time-series telemetry

Train position pings · speed readings over the course of a journey · delay-minutes trend per train over time · track/platform occupancy duration history · simulation tick-duration history · AI decision latency over time. All: high-frequency, append-only, rarely updated after the fact, queried by time range and aggregation — a fundamentally different access pattern than "what is train 12951's current state right now."

| **Store** | **Holds** | **Access pattern** |
| --- | --- | --- |
| PostgreSQL | Authoritative current + historical state, relational integrity | Point lookups, transactional writes |
| Redis | Current hot runtime state only — no history | Point lookups, sub-millisecond |
| InfluxDB | Time-stamped telemetry series | Range queries, aggregation, downsampling, trend dashboards |

## Recommendation: InfluxDB, and why it's justified here

> ✅ Classified **RECOMMENDED** (not REQUIRED, not OPTIONAL) once the platform is generating real telemetry volume. It's purpose-built for exactly this workload: native downsampling/continuous queries so a year of position pings doesn't have to stay at full resolution forever, built-in retention policies per measurement, and it's Grafana-native — which matters because the Observability Service (see 15) already standardizes on Grafana for dashboards. For a small dev/demo dataset, partitioned PostgreSQL tables are an acceptable OPTIONAL fallback — don't stand up InfluxDB just to hold a hundred trains' worth of test data.

| **Option** | **Verdict** |
| --- | --- |
| PostgreSQL + partitioned tables | Fine at small scale; query/retention management gets manual fast at real volume |
| TimescaleDB | Viable alternative (stays in the Postgres ecosystem), but InfluxDB's Grafana-native tooling and simpler downsampling model win here since Grafana is already the platform's dashboard layer |
| InfluxDB | **Recommended** — purpose-built, retention policies, native Grafana source |

## Data model

Measurements: `train_position`, `track_occupancy_duration`, `simulation_tick`, `ai_decision_latency`. **Tags** (indexed, keep low-cardinality): `trainId`, `sectionId`, `simulationId`. **Fields** (the actual values): `lat`, `lon`, `speed`, `delayMinutes`. Retention policy set per measurement (e.g. full resolution for 7 days, downsampled aggregates retained for a year) — matches the pattern already used for the `usage-bucket` retention config in the platform's existing InfluxDB instance.


## Where it plugs into the existing engine

```mermaid
flowchart TD
    PE[Position Engine] --> DW{Dual Write}
    DE[Delay Engine] --> DW
    DW --> K[Kafka: live event for real-time propagation]
    DW --> IDB[(InfluxDB: historical point)]
    K --> WS[WebSocket / SSE - live dashboard, page 12]
    IDB --> GRAF[Grafana - historical trend dashboards, page 15]
```

The Position Engine and Delay Engine (pages 07, 09) **dual-write**: a Kafka event for real-time propagation (unchanged from page 11/12) and an InfluxDB point for historical trend analysis. These are two different tools for two different jobs — Prometheus/Grafana already cover *system* metrics (page 15); InfluxDB covers *domain* telemetry (train behavior over time). Neither replaces the other.


## Failure mode

> ⚠️ InfluxDB sits off the critical path. If it's unreachable, train state progression and live dashboards (which run through Kafka/Redis/WebSocket) are **unaffected** — the write is buffered/retried or dropped-with-alert, never something the simulation engine blocks on.



---


# Page 25: 22 · High-Level Design — Entire RailConnect System

# 22 · High-Level Design — Entire RailConnect System

> 🗺️ This is the map of maps — one level above every numbered page. If 16 is "what classes do I write" and the numbered pages are "how does each capability work," this page is "what are all the moving parts of RailConnect, and how do they talk to each other." C4-style: Context first, then Containers.


## Level 1 — System Context

Who and what interacts with RailConnect as a whole, treating the entire platform as one box.

```mermaid
flowchart TB
    PAX([Passenger])
    OP([Railway Operator / Admin])

    subgraph SYS["RailConnect Platform"]
        RC["Train booking, live operations,\nsimulation & AI-assisted dispatch"]
    end

    PAYGW([Payment Gateway])
    NOTIFPROV([SMS / Email Provider])
    LLM([LLM Provider])

    PAX -->|"Search, book, track trains,\nmanage bookings"| SYS
    OP -->|"Monitor & control live operations,\nrun simulations, approve AI decisions"| SYS
    SYS -->|"Process payments, refunds"| PAYGW
    SYS -->|"Send confirmations, alerts, OTPs"| NOTIFPROV
    SYS -->|"Chat completion, embeddings\n(via Spring AI ChatClient)"| LLM
```


## Level 2 — Containers

Zooming into RailConnect: every deployable service, every datastore, and how they're wired.

```mermaid
flowchart TB
    FE["Frontend\nReact / React Native"]

    subgraph EDGE["Edge"]
        GW["API Gateway\nSpring Cloud Gateway"]
    end

    subgraph CORE["Core Business Services"]
        US["User Service"]
        TC["Train Catalog Service"]
        BK["Booking Service"]
        PAY["Payment Service"]
        NOTIF["Notification Service"]
        REV["Review Service"]
        INS["Insight Service\n(AI assistant, recommendations)"]
    end

    subgraph SIM["Railway Operations / Simulation Service\n(see 23 for internals)"]
        RO["Scheduling + Simulation +\nDispatch + AI Autopilot/RAG"]
    end

    subgraph PLATFORM["Platform Infra"]
        EUREKA["Eureka"]
        CFG["Config Server"]
    end

    subgraph DATA["Data Layer"]
        PG[("PostgreSQL\none schema per service")]
        REDIS[("Redis\nhot state, cache, locks")]
        ES[("Elasticsearch\ntrain/route search")]
        KAFKA[["Kafka\nevent backbone"]]
        INFLUX[("InfluxDB\nsimulation telemetry, 20")]
        QDRANT[("Qdrant\nAI semantic memory, 21")]
    end

    subgraph OBS["Observability"]
        PROM["Prometheus + Grafana"]
        ZIPKIN["Zipkin"]
        ELK["ELK"]
    end

    FE -->|"HTTPS / WebSocket"| GW
    GW --> US & TC & BK & PAY & NOTIF & REV & INS & RO

    US & TC & BK & PAY & NOTIF & REV & INS --> PG
    RO --> PG
    RO --> INFLUX
    RO --> QDRANT
    TC --> ES
    US & TC & BK & PAY & NOTIF & INS & RO --> REDIS

    US & TC & BK & PAY & NOTIF & REV & INS & RO -.->|"publish / consume"| KAFKA

    GW & US & TC & BK & PAY & NOTIF & REV & INS & RO --> EUREKA
    GW & US & TC & BK & PAY & NOTIF & REV & INS & RO --> CFG

    GW & US & TC & BK & PAY & NOTIF & REV & INS & RO -.->|"metrics, traces, logs"| OBS
```


## Container responsibility summary

| **Container** | **Owns** | **Detail page** |
| --- | --- | --- |
| API Gateway | Routing, auth, rate limiting | Base SAD |
| User Service | Profiles, saved passengers, preferences | Base SAD |
| Train Catalog Service | Train/route/schedule master data, seat inventory | 02 |
| Booking Service | Booking orchestration, fare, PNR | Base SAD |
| Payment Service | Payments, cancellations, refunds | Base SAD |
| Notification Service | Email/SMS/push delivery | Base SAD |
| Review Service | Ratings and reviews | Base SAD |
| Insight Service | General AI assistant, recommendations, analytics | Base SAD |
| Railway Operations / Simulation Service | Train generation, real-time simulation, dispatch, AI Autopilot + RAG | 13, 23 (this document's HLD), 16 (LLD) |
> 🔎 Why the Simulation Service is its own box and not folded into Train Catalog: see **13 · Service Boundary Decision** — different scaling profile, different failure mode, different rate of change. This diagram is the visual version of that decision.


## How the three zoom levels relate

| **Level** | **Page** | **Answers** |
| --- | --- | --- |
| System (C4 Context + Container) | 22 (this page) | "What are all the services, and how do they connect?" |
| Simulation subsystem (C4 Container/Component) | 23 | "Inside the Simulation Service, what are the major building blocks?" |
| Class-level (LLD) | 16 | "What do I actually write, class by class?" |


---


# Page 26: 23 · High-Level Design — Simulation Platform

# 23 · High-Level Design — Simulation Platform

> 🗺️ Zooms into the single "Railway Operations / Simulation Service" box from 22. This is the container/component-level view — the major internal building blocks and how they connect — one level above the class-level LLD in 16.


## Component view — inside the Simulation Service

```mermaid
flowchart TB
    GW["API Gateway"] --> API["API Layer\n(REST controllers, §G)"]
    FE["Frontend Dashboard\n(14)"] -->|"WebSocket"| WSGW

    subgraph SIMSVC["Railway Operations / Simulation Service"]
        API --> SCHED
        API --> SIMENG
        API --> AIGW

        subgraph SCHED["Scheduling Engine\n(Simulation A — 04, 05, 06, §B)"]
            GEN["Train Generation Job"]
            TT["Timetable Calculator"]
            CONF["Conflict Validator/Resolver"]
            OPT["Optimizer (OR-Tools, Phase 8)"]
        end

        subgraph SIMENG["Simulation Engine\n(Simulation B — 07, 09, §C)"]
            CLK["Simulation Clock"]
            POS["Position Engine"]
            DEL["Delay Engine"]
            SNAP["Snapshot Manager"]
        end

        subgraph DISP["Dispatch Engine\n(08, §D)"]
            PRI["Priority Engine"]
            JUNC["Junction Arbiter"]
            PLAT["Platform Manager"]
            CMDBUS["Command Bus"]
        end

        subgraph AIGW["AI Gateway\n(10, 19, 21, §E)"]
            AGENT["Spring AI Agent\n+ Tool Registry"]
            SEV["Severity Classifier"]
            POL["Autonomy Policy Service"]
            APPR["Approval Workflow"]
            RAG["RAG Retriever /\nIngestion Pipeline"]
        end

        EVTPUB["Event Publisher"]
        WSGW["Live Projection\nWebSocket Gateway"]

        SCHED --> EVTPUB
        SIMENG --> DISP
        DISP --> CMDBUS --> EVTPUB
        AGENT --> SEV --> POL --> APPR
        POL -->|"auto-execute"| CMDBUS
        APPR -->|"human approved"| CMDBUS
        AGENT --> RAG
        SIMENG --> EVTPUB
        EVTPUB --> WSGW
    end

    SCHED --> PG[("PostgreSQL")]
    SIMENG --> PG
    SIMENG --> REDIS[("Redis\nhot runtime state, locks")]
    DISP --> REDIS
    SIMENG -->|"telemetry"| INFLUX[("InfluxDB\n20")]
    RAG --> QDRANT[("Qdrant\n21")]
    EVTPUB -->|"publish"| KAFKA[["Kafka\n11"]]
    KAFKA -->|"consume"| RAG
    KAFKA --> TC["Train Catalog Service\n(seat/inventory sync)"]
    KAFKA --> NOTIF["Notification Service"]
    AGENT -->|"chat/embeddings"| LLM(["LLM Provider"])
    WSGW -->|"live updates"| FE
```


## Why these four subsystems, and not one engine

| **Subsystem** | **Responsibility** | **Cadence** |
| --- | --- | --- |
| Scheduling Engine | Generates future train operations ahead of time (rolling horizon) | Batch/scheduled — runs before trains exist, not on the hot path |
| Simulation Engine | Advances the clock, positions, delays for trains that already exist | Continuous tick loop — the "heartbeat" of the whole service |
| Dispatch Engine | Resolves conflicts the Simulation Engine surfaces each tick | Reactive — fires only when a conflict is detected |
| AI Gateway | Advises and, within guardrails, acts on top of the above | Event-triggered — anomaly-driven, never on the critical tick path |
> ✅ Each subsystem has a different cadence and a different failure mode, which is exactly why 39 (in the original requirements) insisted on not building one giant `SimulationService` — this diagram is that principle drawn out at the component level, one step above the actual classes in 16 §B–§E.


## Data ownership at this zoom level

| **Store** | **Written by** | **Read by** |
| --- | --- | --- |
| PostgreSQL | Scheduling Engine, Simulation Engine (via Command Bus) | API Layer, Dispatch Engine |
| Redis | Simulation Engine, Dispatch Engine | All subsystems needing current hot state; also the ownership lock (16 §F.5) |
| InfluxDB | Simulation Engine (async, off the tick path) | Grafana, historical trend APIs |
| Qdrant | AI Gateway's ingestion pipeline | AI Gateway's retrieval pipeline only — never a source of live operational truth (21) |
| Kafka | Every subsystem via the shared Event Publisher | AI Gateway (ingestion), Train Catalog, Notification, and the WebSocket Gateway |

## Relationship to 22 and 16

This page is the single "Railway Operations / Simulation Service" box in **22**, expanded. Each subsystem box here (Scheduling Engine, Simulation Engine, Dispatch Engine, AI Gateway) corresponds to one lettered section (§B–§E) in **16**'s class-level LLD — if you need the actual class signatures behind any box above, that's where they live.



---

