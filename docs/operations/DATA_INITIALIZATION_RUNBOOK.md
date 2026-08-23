# RailConnect — Data Initialization & Database Migrations Runbook

## 1. Multi-Database Architecture

RailConnect utilizes isolated PostgreSQL databases for each microservice to enforce strict domain boundaries:

| Microservice | Database Name | Default Port | Flyway Migration Location |
| :--- | :--- | :--- | :--- |
| `user-service` | `railconnect_users` | `5432` | `classpath:db/migration` (`V1`–`V4`) |
| `train-catalog-service` | `railconnect_train_catalogs` | `5432` | `classpath:db/migration` |
| `booking-service` | `railconnect_bookings` | `5432` | `classpath:db/migration` |
| `payment-service` | `railconnect_payments` | `5432` | `classpath:db/migration` |
| `notification-service`| `railconnect_notifications` | `5432` | `classpath:db/migration` |
| `feedback-service` | `railconnect_feedbacks` | `5432` | `classpath:db/migration` |
| `insight-service` | `railconnect_insights` | `5432` | `classpath:db/migration` |
| `simulation-service` | `railconnect_simulations` | `5432` | `classpath:db/migration` (`V1`–`V4`) |

---

## 2. Automatic Provisioning via Docker

When starting the PostgreSQL container, [`docker/pgsql/init.sql`](file:///d:/VK18/My%20Projects/RailConnect/backend/docker/pgsql/init.sql) executes automatically to create all 8 separate databases.

```bash
# Start PostgreSQL container
docker compose up -d postgres
```

---

## 3. Flyway Migration Integrity

- Each service executes Flyway migrations automatically upon startup (`spring.flyway.enabled=true`).
- **Applied migrations (`V1` through `V4`) MUST NEVER be edited in place**.
- New schema changes must be added as sequential migration scripts (e.g. `V5__description.sql`).

---

## 4. Seeding Initial Master Catalog Data

To populate the railway network with static stations (e.g. `BCT` Mumbai Central, `ST` Surat, `BRC` Vadodara, `NDLS` New Delhi) and train templates (e.g. `12951 Mumbai Rajdhani Express`):

1. Start `train-catalog-service`:
   ```bash
   mvn -f train-catalog-service/pom.xml spring-boot:run
   ```
2. The service seeds station coordinates and routes via startup database scripts.

---

## 5. Bootstrapping Superadmin

When starting a fresh system, the superadministrator account is provisioned automatically by `AdminBootstrapRunner` using `INITIAL_ADMIN_EMAIL` and `INITIAL_ADMIN_PASSWORD` from `.env`.
