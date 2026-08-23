# 02 · Existing RailConnect Architecture (Context)

> 🚧 Do not replace this. Extend it. Every design choice in this documentation is checked against these boundaries first.


## Current platform

React / React Native · Spring Boot · Spring Cloud · Spring Cloud Gateway · Eureka · Spring Cloud Config · PostgreSQL · Redis · Apache Kafka · Elasticsearch · Docker · Kubernetes · Prometheus · Grafana · Zipkin · ELK · JWT · RBAC · event-driven microservices.


## Existing service ownership

| **Service** | **Owns** |
| --- | --- |
| API Gateway | Routing, auth, rate limiting |
| User Service | Profiles, saved passengers, preferences |
| Train Catalog Service | Train metadata, routes, stations, schedules, coaches, seats, inventory, seat allocation, RAC, waitlist |
| Booking Service | Booking orchestration, fare calculation, PNR generation, saga coordination |
| Payment Service | Payments, cancellation, refunds, transaction ledger |
| Insight Service | AI assistant, recommendations, analytics, AI-related intelligence |
| Review Service | Ratings and reviews |

## The gap this project fills

> 📍 The existing SAD **intentionally deferred**: Live Train Running Status, Live Train Tracking, and Advanced Delay Prediction. That deferred scope is exactly what this documentation covers.

See **13 · Service Boundary Decision** for whether this new capability extends Train Catalog Service or becomes its own Railway Operations / Simulation Service.

