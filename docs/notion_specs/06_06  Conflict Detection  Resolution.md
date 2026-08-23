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

