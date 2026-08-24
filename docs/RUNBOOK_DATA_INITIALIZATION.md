# RailConnect — Complete Platform Runbook & Data Initialization Guide

This comprehensive runbook details the end-to-end operational lifecycle for RailConnect: initializing PostgreSQL databases, spinning up infrastructure, executing Flyway schema migrations, compiling microservices, running the backend services, and executing API data feeder scripts.

---

DB initialize command : .\scripts\init-local-db.ps1

Redis command : docker exec -it railconnect-redis redis-cli

## 1. Prerequisites & Environment Setup

Verify required tooling before starting:
- **Java:** JDK 25 (`java -version`)
- **Maven:** Apache Maven 3.9+ (`mvn -v`)
- **Docker:** Docker Desktop with Compose (`docker compose version`)
- **PostgreSQL Client (Optional for local DB run):** `psql --version`
- **PowerShell / Python:** PowerShell 7+ or Python 3.10+ (`pip install requests`)

---

## 2. PostgreSQL Multi-Database Initialization

RailConnect employs isolated databases per microservice:
- `railconnect_users`
- `railconnect_train_catalogs`
- `railconnect_bookings`
- `railconnect_payments`
- `railconnect_notifications`
- `railconnect_feedbacks`
- `railconnect_insights`
- `railconnect_simulations`

Choose **Method A** (Docker Compose) or **Method B** (Local PostgreSQL):

### Method A: Docker Compose Automatic Initialization (Recommended)
Docker Compose uses [`docker/pgsql/init.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/docker/pgsql/init.sql) which mounts automatically into `/docker-entrypoint-initdb.d/init.sql` on first container creation:
```powershell
# From backend/ root directory
docker compose up -d postgres
```

### Method B: Local Standalone PostgreSQL Initializer Script
If running PostgreSQL directly on your local machine (without Docker), execute the automated PowerShell initializer script:
```powershell
# Automatically creates all 8 microservice databases and assigns privileges
.\scripts\init-local-db.ps1 -HostName "localhost" -Port 5432 -User "postgres" -Password "password"
```

---

## 3. Infrastructure Spin-Up (Docker Compose)

Start all backing data stores, event streams, search, and observability containers:

```powershell
# Start all infrastructure services in detached mode
docker compose up -d postgres redis kafka influxdb qdrant prometheus grafana kafka-ui
```

*Check container health and port mappings:*
```powershell
docker compose ps
```

---

## 4. Compile & Build Backend Microservices

Build the shared libraries and target services:

```powershell
# 1. Install common dependencies (railconnect-common)
mvn -f railconnect-common/pom.xml clean install -DskipTests

# 2. Package Train Catalog Service (Port 4002)
mvn -f train-catalog-service/pom.xml clean package -DskipTests

# 3. Package Simulation Service (Port 4008)
mvn -f simulation-service/pom.xml clean package -DskipTests

# Optional: Compile ALL services at once
Get-ChildItem -Directory -Exclude ".idea","docker","observability","docs","scripts" | ForEach-Object { mvn -f "$($_.FullName)/pom.xml" compile -DskipTests }
```

---

## 5. Start Microservices

### Option A: Run Locally via Maven (Development Mode)

Open separate terminal windows for each service:

**Terminal 1 — Train Catalog Service (Port 4002):**
```powershell
mvn -f train-catalog-service/pom.xml spring-boot:run
```
*(On boot, Flyway automatically executes `V1__init_train_catalog_schema.sql`)*

**Terminal 2 — Simulation Service (Port 4008):**
```powershell
mvn -f simulation-service/pom.xml spring-boot:run
```
*(On boot, Flyway automatically executes `V1` to `V4` schema migrations and `SimulationDataInitializer` warms up the Qdrant semantic memory)*

**Terminal 3 — User Service (Port 4001):**
```powershell
mvn -f user-service/pom.xml spring-boot:run
```

**Terminal 4 — API Gateway (Port 4000):**
```powershell
mvn -f api-gateway/pom.xml spring-boot:run
```

### Option B: Run Full Platform in Docker Containers
```powershell
docker compose up -d --build
```

---

## 6. API-Driven Master Data Feeder Execution

Once `train-catalog-service` is online on `http://localhost:4002`, populate Stations, Master Trains, Coach compositions, and 30-day rolling inventory pools:

### Method A: Using PowerShell Feeder Script
```powershell
.\scripts\feed_railconnect_data.ps1 -CatalogBaseUrl "http://localhost:4002"
```

### Method B: Using Python Feeder Script (Cross-Platform)
```bash
# Ensure requests is installed: pip install requests
python scripts/feed_railconnect_data.py
```

### Method C: Standalone SQL Import (For Direct DB Client Tools)
If importing directly into PostgreSQL without using REST APIs:
```powershell
# Using PowerShell runner:
.\scripts\seed_simulation_data.ps1 -HostName "localhost" -Port 5432 -Database "railconnect_simulations"

# Or directly via psql:
psql -h localhost -p 5432 -U postgres -d railconnect_simulations -f docs/data/seed_data.sql
```

---

## 7. Verification Commands & REST API Health Checks

Verify your environment using `Invoke-RestMethod` (PowerShell) or `curl`:

```powershell
# 1. Verify Train Catalog Summary (Counts of stations, trains, schedules, inventories)
Invoke-RestMethod -Uri "http://localhost:4002/api/v1/catalog/summary" -Method Get

# 2. Search Trains between Mumbai Central (MMCT) and New Delhi (NDLS)
Invoke-RestMethod -Uri "http://localhost:4002/api/v1/trains?origin=MMCT&destination=NDLS&travelDate=2026-09-19" -Method Get

# 3. Verify Simulation Service Health & Actuator
Invoke-RestMethod -Uri "http://localhost:4008/actuator/health" -Method Get

# 4. Check Qdrant Vector Store Collection Status
Invoke-RestMethod -Uri "http://localhost:6333/collections/operational_memory" -Method Get
```

---

## 8. Observability & Management Dashboards

| Service / Dashboard | URL | Default Credentials | Description |
| :--- | :--- | :--- | :--- |
| **API Gateway** | [http://localhost:4000](http://localhost:4000) | — | Unified API routing entrypoint |
| **Kafka UI** | [http://localhost:8080](http://localhost:8080) | `admin` / `railconnect_kafka_pass` | Kafka topics, event streaming, and consumer group lags |
| **Grafana Dashboards** | [http://localhost:3001](http://localhost:3001) | `admin` / `railconnect_admin_pass` | Real-time OTP, latency, and simulation analytics dashboards |
| **Prometheus** | [http://localhost:9090](http://localhost:9090) | — | Metrics scraping & alerts |
| **InfluxDB Explorer** | [http://localhost:8086](http://localhost:8086) | Org: `railconnect`, Token: `railconnect-token` | High-frequency telemetry time-series query engine |
| **Qdrant Vector DB** | [http://localhost:6333/dashboard](http://localhost:6333/dashboard) | — | Qdrant semantic memory & dense vector store dashboard |

---

## 9. Script Directory Reference

| Script Path | Purpose |
| :--- | :--- |
| [`docker/pgsql/init.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/docker/pgsql/init.sql) | Multi-database SQL init script mounted into PostgreSQL container. |
| [`scripts/init-local-db.ps1`](file:///d:/VK18/My%20Projects/RailConnect/backend/scripts/init-local-db.ps1) | PowerShell script to initialize all 8 microservice databases on local standalone PostgreSQL. |
| [`scripts/feed_railconnect_data.ps1`](file:///d:/VK18/My%20Projects/RailConnect/backend/scripts/feed_railconnect_data.ps1) | PowerShell API data feeder to ingest Stations, Trains, and 30-day inventories. |
| [`scripts/feed_railconnect_data.py`](file:///d:/VK18/My%20Projects/RailConnect/backend/scripts/feed_railconnect_data.py) | Python cross-platform API data feeder. |
| [`scripts/seed_simulation_data.ps1`](file:///d:/VK18/My%20Projects/RailConnect/backend/scripts/seed_simulation_data.ps1) | PowerShell runner for direct SQL seed file imports. |
| [`docs/RailConnect_Simulation_Service.postman_collection.json`](file:///d:/VK18/My%20Projects/RailConnect/backend/docs/RailConnect_Simulation_Service.postman_collection.json) | Ready-to-import Postman collection with all simulation service endpoints, parameters & bodies. |
| [`docs/data/seed_data.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/docs/data/seed_data.sql) | Master SQL seed data script for offline/direct DB ingestion. |
