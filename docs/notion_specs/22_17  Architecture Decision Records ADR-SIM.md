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
