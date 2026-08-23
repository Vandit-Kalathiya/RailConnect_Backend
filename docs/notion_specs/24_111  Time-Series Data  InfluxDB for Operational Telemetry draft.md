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

