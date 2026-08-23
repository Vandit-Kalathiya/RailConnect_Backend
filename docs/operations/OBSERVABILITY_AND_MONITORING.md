# RailConnect — Observability, Metrics & Telemetry Specification

## 1. Observability Architecture

RailConnect provides complete observability across all 9 microservices using Prometheus metrics, Grafana dashboards, Alertmanager, InfluxDB telemetry, and Kafbat Kafka UI.

```mermaid
graph TD
    Services[9 Spring Boot Microservices] -->|Actuator /metrics| Prom[Prometheus :9090]
    SimService[simulation-service :4008] -->|High-Frequency Telemetry| Influx[(InfluxDB :8086)]
    Prom --> Grafana[Grafana :3000]
    Influx --> Grafana
    Kafka[Apache Kafka :9092] --> KafkaUI[Kafka UI :8050]
```

---

## 2. Observability Endpoints & Port Catalogue

| Tool | Port | URL | Credentials / Notes |
| :--- | :---: | :--- | :--- |
| **Grafana Dashboards** | `3000` | `http://localhost:3000` | `admin` / `railconnect_admin_pass` |
| **Prometheus Server** | `9090` | `http://localhost:9090` | Metrics scraping target |
| **Kafka UI (Kafbat)** | `8050` | `http://localhost:8050` | Kafka topic inspection, consumer lag |
| **InfluxDB 2.x UI** | `8086` | `http://localhost:8086` | Telemetry bucket queries |
| **Qdrant Vector UI** | `6333` | `http://localhost:6333/dashboard` | AI Semantic Memory inspection |

---

## 3. Starting Observability Stack

Launch all monitoring services via Docker Compose:
```bash
docker compose up -d prometheus grafana kafka-ui influxdb qdrant
```

---

## 4. Key Metrics Scraped

- **JVM Runtime:** `jvm_memory_used_bytes`, `jvm_threads_live_threads`, `jvm_gc_pause_seconds`
- **HTTP Latency & Throughput:** `http_server_requests_seconds_count`, `http_server_requests_seconds_sum`
- **Kafka Producer/Consumer:** `kafka_consumer_records_consumed_total`, `kafka_consumer_fetch_latency`
- **Simulation Telemetry (InfluxDB):** `train_speed_kmph`, `active_train_count`, `regenerative_energy_kwh`
