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
