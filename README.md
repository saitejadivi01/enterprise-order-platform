# Enterprise Order Platform

**A transactional Java backend for inventory reservations, order lifecycle management and reliable event capture.**

This independent portfolio project uses synthetic inventory data to explore the correctness challenges behind enterprise order processing: concurrent writes, retry safety, access control and failure recovery. It is a backend reference implementation, not a live commerce system.

`Java 21` · `Spring Boot 4.1.3` · `PostgreSQL 17` · `Spring Security` · `Flyway` · `Docker` · `JUnit 5` · `GitHub Actions`

## Architecture

```mermaid
flowchart LR
    C[API client] --> S[Spring Security]
    S --> A[Versioned REST API]
    A --> B[Order application service]
    B --> R[JDBC repository]
    R --> P[(PostgreSQL)]
    P --- I[Inventory]
    P --- O[Orders]
    P --- K[Idempotency keys]
    P --- E[Transactional event journal]
    A -.-> M[Actuator / Prometheus]
```

A modular monolith keeps inventory, order and event writes in one database transaction. Separating them into networked services would require distributed consistency mechanisms that are unnecessary for this initial scope. See [architecture decisions](docs/architecture.md).

## Engineering highlights

| Concern | Implementation |
|---|---|
| Concurrent inventory updates | Conditional atomic SQL update; PostgreSQL row locks and non-negative stock constraint |
| Retry safety | Unique owner-scoped idempotency key; payload comparison; duplicates return the current order |
| Order lifecycle | Explicit state machine; locked transitions; repeated cancellation does not release stock twice |
| Event consistency | Append-only event journal in the same transaction as order changes; unique order/version constraint |
| Security | OAuth2 JWT resource server with issuer, audience and scope checks; ownership-filtered queries; local-only Basic authentication |
| API quality | Versioned endpoints, bean validation, RFC 9457 problem details for domain/validation errors |
| Operations | Health probes, protected Prometheus metrics, graceful shutdown, non-root container |
| Delivery | PostgreSQL migrations, CI workflow with unit/integration tests and container build |

The event journal is durable but has **no external event publisher yet**. No Kafka delivery, exactly-once delivery, load-test results or production deployment are claimed.

## Quick start (Docker Desktop + Compose)

```bash
cp .env.example .env
# Edit .env and choose local-only passwords before starting.
docker compose up --build -d
docker compose logs -f api
```

Once the API reports that it has started, press Ctrl-C to stop following logs (the containers keep running). Seed the sample data and exercise the API:

```bash
./scripts/seed-demo.sh
# Set this to the DEMO_PASSWORD in your .env file:
export DEMO_PASSWORD='your-local-demo-password'
./scripts/smoke-test.sh
```

API: `http://localhost:8080` · Health: `http://localhost:8080/actuator/health`

Both exposed ports bind to localhost. The demo users `demo` and `other` use the same local-only password; the second user demonstrates ownership isolation. Never expose the local profile to the public internet. Shut down with `docker compose down`; use `docker compose down -v` only if you intend to delete local data.

## API examples

```bash
curl -i -u "demo:$DEMO_PASSWORD" \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: example-order-001' \
  -d '{"sku":"LAPTOP-001","quantity":2}' \
  http://localhost:8080/api/v1/orders
```

The first success returns `201 Created`, a `Location` header and an order in state `RESERVED`. Repeat the same request/key for `200 OK` and `Idempotent-Replay: true`. A changed payload with that key returns `409 Conflict`. Use a new key for a new order.

```bash
# Replace ORDER_ID with the UUID from the create response.
curl -u "demo:$DEMO_PASSWORD" http://localhost:8080/api/v1/orders/ORDER_ID
curl -u "demo:$DEMO_PASSWORD" -X POST http://localhost:8080/api/v1/orders/ORDER_ID/confirm
```

| Method | Path | Behavior |
|---|---|---|
| POST | `/api/v1/orders` | Reserve stock and create order |
| GET | `/api/v1/orders?page=0&size=20` | List caller's orders |
| GET | `/api/v1/orders/{id}` | Fetch owned order |
| POST | `/api/v1/orders/{id}/confirm` | Confirm reservation (terminal) |
| POST | `/api/v1/orders/{id}/cancel` | Cancel reservation and release stock (terminal) |

See the [OpenAPI contract](docs/openapi.yaml) for request and response schemas. This is a static contract; a Swagger UI server is not bundled.

## Testing and development

Requires Java 21, Maven 3.9+, and a disposable PostgreSQL 17 database for integration tests.

```bash
mvn test                       # Unit tests; no database required
# WARNING: integration tests truncate all application tables. Use a disposable DB.
# Example: start only the local database in a fresh Compose environment.
docker compose up -d db
export DB_URL=jdbc:postgresql://localhost:5432/orders
export DB_USER=orders
export DB_PASSWORD='your-local-db-password'
mvn verify                     # Unit + real HTTP/PostgreSQL integration tests
```

CI provisions a fresh database. Integration cases cover concurrent oversell prevention, same-key concurrency, failed-request rollback, retry conflicts, owner isolation, unauthorized requests, validation and terminal transitions. See [verification notes](docs/verification.md) for actual execution status.

## Production profile (configuration example)

The default `prod` profile expects `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_ISSUER_URI` and `JWT_AUDIENCE`. Configure a trusted external identity provider to issue tokens with `orders.read`, `orders.write` and/or `orders.ops` scopes. The caller's JWT subject is the ownership key; use a single configured issuer. Terminate TLS at a trusted ingress. Do not use demo credentials or the local profile outside local development.

Before real production use, add database migration/runtime role separation, secret management, token integration tests, a threat model, rate limiting, resource quotas, dependency/container scanning, load tests and infrastructure deployment validation. Inventory replenishment, reservation expiry and event delivery are future work.

## Repository layout

```text
src/main/java/com/saiteja/orders/
  config/        Authentication and authorization
  order/         Domain state, application service and JDBC adapter
  web/           REST controllers and error handling
src/main/resources/db/migration/  Versioned PostgreSQL schema
src/test/        Unit and HTTP/PostgreSQL integration tests
docs/            Architecture, API contract, verification notes
scripts/         Demo data and smoke test
.github/         Continuous integration workflow
```

## Next engineering milestones

- Publish events via a transactional outbox relay (at-least-once delivery and consumer deduplication).
- Add reservation expiration and administrative inventory management.
- Add AWS ECS/RDS deployment and OpenTelemetry traces.
- Add reproducible latency and throughput benchmarks.

Built as a portfolio reference with no proprietary code or customer data. No license is selected; choose one before publishing if you intend to grant reuse rights.
