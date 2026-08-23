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
