# Chaos Engineering Lite — Event-Driven Microservices Platform

An event-driven chaos engineering sandbox built with Spring Boot 3, Spring Cloud 2023,
Kafka (KRaft), Redis, Debezium CDC, and React. All inter-service coordination is asynchronous;
synchronous calls are limited to validation paths protected by Resilience4j.

## Architecture

```
                              ┌─────────────────────────────┐
                              │    React Dashboard :3000    │
                              │  Dashboard | Users | Orders │
                              │  Chaos Lab | Event Stream   │
                              └──────────────┬──────────────┘
                                             │ (JWT)
                              ┌──────────────▼──────────────┐
                              │   API Gateway :8080         │
                              │   Spring Cloud Gateway +    │
                              │   LoadBalancer (lb://...)   │
                              └──┬────────┬────────┬────────┘
                                 │        │        │
                  ┌──────────────▼──┐ ┌───▼────┐ ┌─▼────────────┐
                  │  user-service   │ │ order  │ │ chaos-service │
                  │    :8081        │◄┤:8082   │ │    :8083      │
                  │  (Postgres      │ │(Feign  │ │  control plane│
                  │   userdb)       │ │ lb://) │ │               │
                  └────┬──────┬─────┘ └─┬──┬───┘ └──┬──────┬─────┘
                       │      │         │  │        │      │
                  ┌────▼──┐ ┌─▼─────────▼──▼──┐ ┌───▼─┐ ┌──▼────┐
                  │ WAL   │ │   Apache Kafka  │ │Redis│ │Eureka │
                  │(logic)│ │     (KRaft)     │ │cache│ │:8761  │
                  └──┬────┘ │  orders.events  │ │rules│ └───────┘
                     │      │  chaos.events   │ │audit│
                ┌────▼────┐ │  cdc.public.*   │ └─────┘
                │Debezium │ │  system.metrics │
                │ :8084   ├─┤                 │
                └─────────┘ └──────┬──────────┘
                                   │
                 ┌─────────────────┼─────────────────┐
            ┌────▼────┐  ┌─────────▼──────┐   ┌──────▼──────┐
            │Prometheus│  │  Grafana :3001 │   │ Zipkin :9411│
            │  :9090   │  │ event-driven + │   │  tracing    │
            └──────────┘  │ chaos dashboards│   └─────────────┘
                          └────────────────┘
```

### Event topology

| Topic              | Producer            | Consumers                       | Purpose                                    |
|--------------------|---------------------|---------------------------------|--------------------------------------------|
| `orders.events`    | order-service, chaos-service (backlog) | (any)       | Domain events: `OrderCreatedEvent`, `OrderFailedEvent` |
| `chaos.events`     | chaos-service       | user-service, order-service     | `FailureInjectedEvent` control plane        |
| `cdc.public.users` | Debezium            | chaos-service                   | Row-level CDC of `userdb.public.users`      |
| `cdc.public.orders`| Debezium            | chaos-service                   | Row-level CDC of `orderdb.public.orders`    |
| `system.metrics`   | chaos-service       | (Kafka UI / inspection)         | Aggregated CDC counters                     |
| `*.DLT`            | Spring Kafka error  | operators                       | Dead-letter topics for poison messages       |

## Quick Start (Docker — full stack)

```bash
./mvnw package -DskipTests
docker compose up -d --build
```

Wait ~90s for Eureka → Kafka → services → Debezium to converge, then run the smoke test:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

The smoke test creates a user + order, injects chaos, and validates
Kafka topics, Debezium CDC, Redis state, and Zipkin service registration.

## Quick Start (local dev, no Docker for Java services)

### Prerequisites
- Java 17+, Maven 3.9+, Node 18+
- Docker running (for Postgres, Kafka, Redis, Debezium, Zipkin, Prometheus, Grafana)

```bash
# 1. Bring up infra only
docker compose up -d postgres kafka redis debezium zipkin prometheus grafana discovery-server

# 2. Start Spring services (any order after discovery)
./mvnw -pl api-gateway spring-boot:run
./mvnw -pl user-service spring-boot:run
./mvnw -pl order-service spring-boot:run
./mvnw -pl chaos-service spring-boot:run

# 3. Start frontend
cd frontend && npm install && npm run dev
```

## Service URLs

| Service             | URL                                   |
|---------------------|---------------------------------------|
| React Dashboard     | http://localhost:3000                 |
| API Gateway         | http://localhost:8080                 |
| Eureka Dashboard    | http://localhost:8761                 |
| User Service        | http://localhost:8081                 |
| Order Service       | http://localhost:8082                 |
| Chaos Service       | http://localhost:8083                 |
| Debezium Connect    | http://localhost:8084                 |
| Kafka UI            | http://localhost:8090                 |
| Kafka (external)    | localhost:9094                        |
| Postgres            | localhost:5432 (chaos/chaos123)       |
| Redis               | localhost:6379                        |
| Swagger UI          | http://localhost:8080/swagger-ui.html |
| Prometheus          | http://localhost:9090                 |
| Grafana             | http://localhost:3001 (admin/admin)   |
| Zipkin              | http://localhost:9411                 |
| Kafka exporter      | http://localhost:9308/metrics         |
| Redis exporter      | http://localhost:9121/metrics         |

## API Reference

### Auth (via Gateway)
```
POST /api/auth/login   body: {"username":"admin","password":"admin"}
```

### Users
```
GET    /api/users
POST   /api/users       body: {"name":"Alice","email":"alice@example.com"}
GET    /api/users/{id}
PUT    /api/users/{id}
DELETE /api/users/{id}
```

### Orders (calls user-service via Feign)
```
GET    /api/orders
POST   /api/orders      body: {"userId":1,"product":"Laptop","quantity":1,"price":999.99}
GET    /api/orders/{id}
GET    /api/orders/user/{userId}
PATCH  /api/orders/{id}/status?status=CONFIRMED
```

### Chaos Control (via chaos-service :8083)
```
GET  /chaos/status               — rule state (from Redis) per service
POST /chaos/inject               — upsert a rule (propagates via chaos.events)
POST /chaos/reset-all            — clear all rules
GET  /chaos/audit                — audit log of issued commands
GET  /chaos/rules                — alias of /chaos/status
GET  /chaos/cdc/stats            — aggregated Debezium CDC counters
POST /chaos/publish              — publish FailureInjectedEvent bypassing Redis
POST /chaos/backlog/start?total=1000&ratePerSecond=100
GET  /chaos/backlog/status
POST /chaos/backlog/stop
```

Sample inject body:
```json
{ "service": "user-service", "type": "latency",
  "enabled": true, "latencyMs": 300, "failureRate": 0, "ttlSeconds": 60 }
```

## Chaos Scenarios

### Trip the Circuit Breaker
```bash
# 1. Set user-service to fail 80% of requests
curl -X POST "localhost:8083/chaos/inject" \
  -H "Content-Type: application/json" \
  -d '{"service":"user-service","type":"failure","enabled":true,"latencyMs":0,"failureRate":80}'

# 2. Create 15 orders (each calls user-service via Feign)
for i in {1..15}; do
  curl -X POST "localhost:8080/api/orders" \
    -H "Authorization: Bearer <token>" \
    -H "Content-Type: application/json" \
    -d "{\"userId\":1,\"product\":\"Item-$i\",\"quantity\":1,\"price\":9.99}"
done

# 3. Watch circuit breaker open — orders return fallback
curl "localhost:8082/actuator/health"
```

### Latency Spike
```bash
curl -X POST "localhost:8083/chaos/inject" \
  -d '{"service":"all","type":"latency","enabled":true,"latencyMs":5000,"failureRate":0}'
```

### Full Service Outage
```bash
curl -X POST "localhost:8083/chaos/inject" \
  -d '{"service":"user-service","type":"service-down","enabled":true,"latencyMs":0,"failureRate":0}'
```

### Reset Everything
```bash
curl -X POST "localhost:8083/chaos/reset-all"
```

## Resilience Patterns Demonstrated

| Pattern          | Where                            | Behavior                                    |
|------------------|----------------------------------|---------------------------------------------|
| Circuit Breaker  | order-service → user-service     | Opens after 50% failure rate, fallback fires |
| Retry            | order-service → user-service     | 3 attempts with 500ms backoff               |
| Time Limiter     | Feign + Resilience4j             | 10s envelope on the user validation call     |
| Bulkhead         | order-service → user-service     | Max 10 concurrent calls                     |
| Rate Limiter     | order-service → user-service     | 20 req/s limit                              |
| Fallback         | Feign fallbackFactory            | Returns cached/default user on failure       |
| Discovery-routed | api-gateway (`lb://`)            | Load-balanced via Eureka, no hard-coded hosts |
| Idempotent consume| Redis-tracked eventId (per svc) | Events replayed without duplicate side effects|
| DLT               | `*.events.DLT`                  | Poison messages quarantined after retries     |
| Cache-aside       | user-service (Redis)             | TTL 120s; invalidated on update/delete       |
| CDC               | Debezium → `cdc.public.*`        | Row-level change events, no dual-writes      |

## Event Stream Dashboard (Phase 11)

The React app's **Event Stream** tab polls `chaos-service` and renders:

- Per-table CDC counters (`c/u/d/r`) for `users` and `orders`
- Cumulative throughput chart for CDC and synthetic backlog
- Kafka backlog simulator controls (start / stop / progress bar)

## Operational Runbook

### Smoke test
```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

### Inspect Kafka from inside the cluster
```bash
docker exec chaos-kafka /usr/bin/kafka-topics --bootstrap-server kafka:9092 --list
docker exec chaos-kafka /usr/bin/kafka-console-consumer --bootstrap-server kafka:9092 \
  --topic orders.events --from-beginning --timeout-ms 5000
```

### Debezium connector status
```bash
curl http://localhost:8084/connectors/users-connector/status
curl http://localhost:8084/connectors/orders-connector/status
```

### Redis introspection
```bash
docker exec chaos-redis redis-cli KEYS '*'
docker exec chaos-redis redis-cli LRANGE chaos:audit 0 10
```

### Re-register Debezium connectors (if CDC topics don't appear)
```bash
docker compose run --rm debezium-init
```

### Grafana
- Default dashboards are provisioned under `monitoring/grafana/provisioning`.
- Login: `admin / admin`.
- Includes `chaos-dashboard` and `event-driven-dashboard` (Kafka lag, Redis ops, CDC rate).

## Known Behaviors & Gotchas

- **First Feign call cold-start** — the first `order → user` call after a full restart may take
  several seconds while Eureka/LoadBalancer warm up. Feign `connectTimeout=3s` / `readTimeout=8s`
  and a 10s Time Limiter are configured to give the call a reasonable envelope.
- **Debezium snapshot race** — connectors must be registered *after* Hibernate creates the tables.
  The `debezium-init` one-shot container retries, but a hard-restart of Postgres may require
  running it again.
- **Kafka KRaft** — Cluster ID is a fixed 22-char base64 UUID in `docker-compose.yml`. Changing it
  requires clearing the `kafka-data` volume.
- **JPA `ddl-auto`** — Postgres uses `update`, H2 (local) uses `create-drop`; the Docker env
  overrides force the Postgres driver to be preferred when both drivers are on the classpath.

## Repository Layout

```
.
├── api-gateway/         Spring Cloud Gateway, JWT auth, lb:// routes
├── common-events/       Shared DTOs + Kafka topic constants
├── discovery-server/    Eureka
├── user-service/        Users + Postgres + Redis cache + Kafka consumer (chaos.events)
├── order-service/       Orders + Postgres + Feign(user) + Kafka producer (orders.events)
├── chaos-service/       Control plane: Redis rule store, Kafka publisher,
│                         CDC aggregator, backlog simulator, audit log
├── frontend/            React + Vite + Tailwind dashboard
├── docker/              Postgres init + Debezium connector JSONs + register script
├── monitoring/          Prometheus + provisioned Grafana dashboards
├── scripts/             smoke-test.ps1 (end-to-end validation)
└── docker-compose.yml   16-container stack
```
