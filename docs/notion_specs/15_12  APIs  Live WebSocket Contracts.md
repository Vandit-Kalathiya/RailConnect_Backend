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

