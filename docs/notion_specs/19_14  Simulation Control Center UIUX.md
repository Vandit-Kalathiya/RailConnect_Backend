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

