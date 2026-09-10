# RailConnect Simulation Service — Step-by-Step User & Operations Guide

> **Service Port:** `4008` | **Service Name:** `simulation-service` | **Virtual Clock Acceleration:** `1.0x` – `60.0x` | **Protocol:** REST + STOMP WebSockets

The **RailConnect Simulation Service** is an enterprise real-time operational engine designed for transit simulation, rolling timetable generation, physics-based train tracking, delay propagation, deterministic dispatching, and AI-assisted incident resolution.

---

## Table of Contents
1. [Prerequisites & Environment Setup](#1-prerequisites--environment-setup)
2. [Step 1: Starting Required Infrastructure](#step-1-starting-required-infrastructure)
3. [Step 2: Starting Microservice Dependencies](#step-2-starting-microservice-dependencies)
4. [Step 3: Creating & Initializing a Simulation Scenario](#step-3-creating--initializing-a-simulation-scenario)
5. [Step 4: Rolling Horizon Train & Schedule Generation](#step-4-rolling-horizon-train--schedule-generation)
6. [Step 5: Starting & Controlling the Simulation Clock](#step-5-starting--controlling-the-simulation-clock)
7. [Step 6: Real-Time Live Tracking via WebSockets](#step-6-real-time-live-tracking-via-websockets)
8. [Step 7: Injecting Operational Incidents & Delays](#step-7-injecting-operational-incidents--delays)
9. [Step 8: Manual Dispatching Commands](#step-8-manual-dispatching-commands)
10. [Step 9: AI Dispatch Copilot, RAG & Autopilot](#step-9-ai-dispatch-copilot-rag--autopilot)
11. [Step 10: Live Station Display Boards & Disruption Feeds](#step-10-live-station-display-boards--disruption-feeds)
12. [Step 11: Analytics, Energy Estimation & OTP Reports](#step-11-analytics-energy-estimation--otp-reports)
13. [Troubleshooting & FAQ](#troubleshooting--faq)

---

## 1. Prerequisites & Environment Setup

Before starting the simulation engine, ensure you have:
- **Java 25 JDK** (`java -version`)
- **Maven 3.9+** (`mvn -v`)
- **Docker & Docker Compose**
- Configured `.env` file at the root of `backend/` with PostgreSQL, Kafka, Redis, InfluxDB, and Qdrant credentials.

Verify properties in `.env`:
```properties
SIMULATION_SERVICE_PORT=4008
SIMULATION_SERVICE_DB_URL=jdbc:postgresql://localhost:5432/railconnect_simulations
SIMULATION_TICK_INTERVAL_MS=1000
TRAIN_CATALOG_SERVICE_URL=http://localhost:4002
INFLUXDB_URL=http://localhost:8086
INFLUXDB_TOKEN=railconnect-token
INFLUXDB_ORG=railconnect
INFLUXDB_BUCKET=railconnect_telemetry
INFLUXDB_ENABLED=true
QDRANT_HOST=localhost
QDRANT_PORT=6333
QDRANT_GRPC_PORT=6334
QDRANT_COLLECTION_NAME=operational_memory
```

---

## 2. Step 1: Starting Required Infrastructure

Launch all required backing datastores and message brokers:

```bash
# From backend/ root directory
docker compose up -d postgres redis kafka influxdb qdrant
```

Verify service health:
```bash
docker ps
```
- PostgreSQL: `localhost:5432`
- Redis: `localhost:6379`
- Kafka: `localhost:9092`
- InfluxDB: `localhost:8086`
- Qdrant: `localhost:6333` (HTTP) / `6334` (gRPC)

---

## 3. Step 2: Starting Microservice Dependencies

The Simulation Service interacts with `train-catalog-service` to retrieve static railway topology (stations, tracks, platforms, and train templates).

```bash
# Terminal 1: Start Train Catalog Service
mvn -f train-catalog-service/pom.xml spring-boot:run

# Terminal 2: Start Simulation Service
mvn -f simulation-service/pom.xml spring-boot:run
```

Once started, `simulation-service` will be live on `http://localhost:4008`.

---

## 4. Step 3: Creating & Initializing a Simulation Scenario

To run a simulation, first create a simulation run entity with a custom clock mode and speed factor:

```http
POST /api/v1/simulations
Host: localhost:4008
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_ADMIN,ROLE_DISPATCHER

{
  "name": "Western Railway Corridor Rush Hour",
  "clockMode": "ACCELERATED",
  "speedFactor": 5.0,
  "seed": 42
}
```

**Response (HTTP 201 Created):**
```json
{
  "id": "e9b2512f-65cb-44df-a292-6ca0fe155a01",
  "name": "Western Railway Corridor Rush Hour",
  "status": "CREATED",
  "clockMode": "ACCELERATED",
  "speedFactor": 5.0,
  "seed": 42,
  "simulationTime": "2026-08-23T14:00:00Z"
}
```
*Save the returned `id` (e.g. `e9b2512f-65cb-44df-a292-6ca0fe155a01`) for subsequent steps.*

---

## 5. Step 4: Rolling Horizon Train & Schedule Generation

Generate concrete train runs, schedules, coach compositions, and seat inventories for your simulation horizon:

```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/generate
Host: localhost:4008
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_ADMIN,ROLE_DISPATCHER

{
  "horizonDays": 1,
  "mode": "ON",
  "seed": 42
}
```

### Generation Modes:
- **`ON`**: Generates full operational runs and persists them to `railconnect_simulations`.
- **`DRY_RUN`**: Previews train runs and detects potential schedule/track chokepoints without persisting.
- **`OFF`**: Disables rolling generation.

**Response:**
```json
{
  "id": "a1b2c3d4-0000-0000-0000-000000000001",
  "simulationId": "e9b2512f-65cb-44df-a292-6ca0fe155a01",
  "horizonDays": 1,
  "mode": "ON",
  "trainsGenerated": 48,
  "conflictsDetected": 0,
  "status": "COMPLETED"
}
```

---

## 6. Step 5: Starting & Controlling the Simulation Clock

### 6.1 Start the Simulation
Starts the physics loop and advances virtual time:

```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/start
Host: localhost:4008
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_ADMIN,ROLE_DISPATCHER

{
  "startTime": "2026-08-23T06:00:00Z",
  "speedFactor": 10.0
}
```

### 6.2 Dynamically Adjust Clock Speed
Accelerate or decelerate virtual time on-the-fly (1.0x to 60.0x):
```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/speed
Host: localhost:4008
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_ADMIN,ROLE_DISPATCHER

{
  "speedFactor": 30.0
}
```

### 6.3 Pause, Resume, and Stop
- **Pause Physics Loop:** `POST /api/v1/simulations/{id}/pause`
- **Resume Physics Loop:** `POST /api/v1/simulations/{id}/resume`
- **Stop Simulation:** `POST /api/v1/simulations/{id}/stop`

---

## 7. Step 6: Real-Time Live Tracking via WebSockets

Subscribe to real-time telemetry points and dispatch events using any STOMP/WebSocket client:

### Connection Details:
- **WebSocket URL:** `ws://localhost:4008/ws/simulation` (or SockJS fallback: `http://localhost:4008/ws/simulation`)
- **Heartbeat:** `10000ms / 10000ms`

### Subscribed Topics:
1. **`/topic/clock`**: Real-time virtual clock tick events
   ```json
   {
     "simulationId": "e9b2512f-65cb-44df-a292-6ca0fe155a01",
     "currentVirtualTime": "2026-08-23T06:45:12Z",
     "speedFactor": 10.0,
     "activeTrainsCount": 14
   }
   ```

2. **`/topic/trains`**: High-frequency train physics positions
   ```json
   {
     "trainOperationId": "3f4c019a-2928-4f30-b028-fd9f95dda24c",
     "trainNumber": "12951",
     "trainName": "Mumbai Rajdhani Express",
     "state": "RUNNING",
     "currentSpeedKmph": 128.4,
     "latitude": 19.1136,
     "longitude": 72.8697,
     "currentSection": "SEC_BCT_BOR_02",
     "delayMinutes": 2
   }
   ```

3. **`/topic/dispatches`**: Dispatch decisions and platform allocation alerts.

---

## 8. Step 7: Injecting Operational Incidents & Delays

Simulate equipment breakdowns, signal failures, track maintenance, or weather disruptions:

```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/dispatch/inject-delay
Host: localhost:4008
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_DISPATCHER

{
  "trainOperationId": "3f4c019a-2928-4f30-b028-fd9f95dda24c",
  "delayMinutes": 18,
  "cause": "SIGNAL_FAILURE",
  "sectionCode": "SEC_SURAT_NORTH_01"
}
```

> **Cascading Propagation:** The `DelayEngine` will automatically calculate downstream train conflicts and propagate secondary delays to following trains along the same corridor block section.

---

## 9. Step 8: Manual Dispatching Commands

Operators can manually override signals, platform allocations, and train precedence:

### 8.1 Hold a Train
```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/dispatch/hold
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_DISPATCHER

{
  "trainOperationId": "3f4c019a-2928-4f30-b028-fd9f95dda24c",
  "holdDurationSeconds": 600,
  "reason": "Wait for VIP express train crossing",
  "actor": "DISPATCHER_WEST"
}
```

### 8.2 Release a Held Train
```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/dispatch/release
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_DISPATCHER

{
  "trainOperationId": "3f4c019a-2928-4f30-b028-fd9f95dda24c",
  "reason": "Crossing cleared, safe to proceed",
  "actor": "DISPATCHER_WEST"
}
```

### 8.3 Platform Reassignment
```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/dispatch/platform
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_DISPATCHER

{
  "trainOperationId": "3f4c019a-2928-4f30-b028-fd9f95dda24c",
  "platformId": "BCT_PF_03",
  "reason": "Platform 1 track defect",
  "actor": "DISPATCHER_WEST"
}
```

---

## 10. Step 9: AI Dispatch Copilot, RAG & Autopilot

RailConnect incorporates **Spring AI**, **Qdrant Vector DB**, and **Deterministic Safety Validators** to advise operators during high-congestion events.

### 10.1 Query AI Copilot Resolution Advice
```http
POST /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/ai/evaluate
Content-Type: application/json
X-User-Id: admin-001
X-User-Roles: ROLE_DISPATCHER

{
  "conflictType": "JUNCTION_CONTENTION",
  "primaryTrainId": "TRAIN_OP_12951",
  "conflictingTrainId": "TRAIN_OP_12953",
  "sectionCode": "JUNCT_SURAT_NORTH"
}
```

**Response:**
```json
{
  "recommendationId": "f5e4d3c2-b1a0-9988-7766-554433221100",
  "suggestedAction": "HOLD_SECONDARY",
  "targetTrainOperationId": "TRAIN_OP_12953",
  "holdDurationSeconds": 240,
  "confidenceScore": 0.94,
  "rationale": "Train 12951 (Rajdhani Express) has higher hierarchy precedence (Level 4) than Train 12953 (Express, Level 2). Holding 12953 saves 8.4 minutes of aggregate network delay.",
  "safetyValidationPassed": true
}
```

### 10.2 Query Historical RAG Precedents
Retrieve similar past resolved incidents using dense vector semantic search:
```http
GET /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/ai/rag/precedents?query=Signal+failure+at+Surat+junction&topK=3
```

---

## 11. Step 10: Live Station Display Boards & Disruption Feeds

Retrieve live arrival/departure boards for any station (with dynamic platform allocations and calculated delays):

```http
GET /api/v1/simulations/e9b2512f-65cb-44df-a292-6ca0fe155a01/passenger/stations/BCT/board
```

**Response:**
```json
{
  "stationCode": "BCT",
  "stationName": "Mumbai Central",
  "currentTime": "2026-08-23T06:30:00Z",
  "arrivals": [
    {
      "trainNumber": "12951",
      "trainName": "Mumbai Rajdhani Express",
      "scheduledTime": "2026-08-23T06:40:00Z",
      "estimatedTime": "2026-08-23T06:48:00Z",
      "delayMinutes": 8,
      "platform": "PF-2",
      "status": "DELAYED"
    }
  ],
  "departures": [ "..." ]
}
```

---

## 12. Step 11: Analytics, Energy Estimation & OTP Reports

Evaluate scenario outcomes, energy consumption, and on-time performance (OTP):

- **On-Time Performance (OTP):**
  `GET /api/v1/simulations/{id}/analytics/otp`
  Returns percentage on-time vs minor delay (<15m) vs severe delay (>60m).

- **Physics-Based Energy Estimation:**
  `GET /api/v1/simulations/{id}/analytics/energy`
  Calculates aggregate kWh consumed, regenerative braking recovery (20% recapture), specific energy consumption (SEC), and CO2 emissions averted.

- **Chokepoints & Bottlenecks:**
  `GET /api/v1/simulations/{id}/analytics/bottlenecks`
  Identifies junction sections and station platform blocks with the highest contention index.

---

## 13. Troubleshooting & FAQ

#### Q1: Train positions are not moving on the map.
- Check if the simulation is started: Verify status is `RUNNING` via `GET /api/v1/simulations/{id}`.
- If status is `PAUSED`, call `POST /api/v1/simulations/{id}/resume`.
- Ensure clock speed factor is $\ge 1.0$.

#### Q2: `train-catalog-service` connection errors in logs.
- Verify `train-catalog-service` is active on port `4002`.
- Check `TRAIN_CATALOG_SERVICE_URL` in `.env`.

#### Q3: InfluxDB or Qdrant connection warnings.
- If you are running locally without InfluxDB, set `INFLUXDB_ENABLED=false` in `.env`.
- Ensure Qdrant container is listening on port `6334` (gRPC).
