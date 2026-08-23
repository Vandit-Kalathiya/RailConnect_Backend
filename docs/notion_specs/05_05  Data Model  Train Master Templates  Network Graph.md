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
