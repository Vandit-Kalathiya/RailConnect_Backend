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

