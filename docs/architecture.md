# Architecture and decision records

## ADR-001: Modular monolith and JDBC

**Decision:** One Spring Boot process and one PostgreSQL database. Use explicit SQL via JdbcClient where conditional updates, locks and transaction boundaries are important.

**Alternatives:** JPA provides richer object mapping but would obscure some SQL concurrency semantics in this small model. Separate inventory and order microservices would require saga/compensation logic. A single process is easier to run and reason about. Extract modules only when independent scaling or ownership justifies it.

## ADR-002: Atomic reservation and idempotency

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API / service
    participant D as PostgreSQL
    C->>A: POST /orders + idempotency key
    A->>D: BEGIN; INSERT key ON CONFLICT DO NOTHING
    alt new key
        A->>D: Conditional inventory decrement
        alt stock available
            A->>D: INSERT order; INSERT event
            A->>D: COMMIT
            A-->>C: 201 + Location
        else stock unavailable
            A->>D: ROLLBACK
            A-->>C: 409 Conflict
        end
    else existing key
        A->>D: Read key and compare payload
        A-->>C: 200 replay or 409 mismatch
    end
```

PostgreSQL READ COMMITTED is assumed. A conflicting insert waits for the other transaction; the following SELECT sees the committed key. The deferred foreign key permits key acquisition before the order exists while ensuring a committed key references a real order. An atomic inventory update rechecks its condition after a competing update, preventing oversell. Failed requests roll back the key and stock changes. The key is scoped to authenticated owner. Replays return the current state rather than the original serialized response. Keys are retained indefinitely in this demo; introduce explicit retention policy before production.

## ADR-003: State machine and event journal

```mermaid
stateDiagram-v2
    [*] --> RESERVED
    RESERVED --> CONFIRMED
    RESERVED --> CANCELLED
    CONFIRMED --> [*]
    CANCELLED --> [*]
```

Order creation immediately deducts available inventory. Confirmation finalizes the reservation without another deduction. Cancellation restores inventory once. Order transitions lock the order row before reading the state. Same-state requests are harmless replays; cross-terminal transitions are conflicts. Every successful state change appends an event in the same transaction. A unique order/version pair avoids duplicate event records.

This journal is not a fully implemented outbox delivery system. A future relay should claim work using `FOR UPDATE SKIP LOCKED`, implement bounded retries and dead-letter handling, and use event IDs for consumer deduplication. Do not claim exactly-once delivery across PostgreSQL and a broker.

## ADR-004: Security boundary

Single trusted JWT issuer and required audience, with separate read/write/operations scopes. Every order lookup filters by caller subject. Caller A cannot infer whether caller B's order exists through the lookup endpoint. Local Basic authentication is for loopback demos only; CSRF is disabled for stateless API use and local clients must not expose it to browsers or public networks. Public health exposes no details. Production TLS, ingress limits, token revocation policy, logging/redaction and secret rotation remain deployment concerns.

## Failure scenarios

| Scenario | Intended outcome |
|---|---|
| Client retries after lost response | Same key returns same order identity |
| Two clients compete for limited stock | One succeeds if only one can be served; other gets 409 |
| DB failure while appending event | Entire reservation transaction rolls back |
| Concurrent cancellation/confirmation | Row lock serializes; terminal state wins |
| Unexpected server error | No internal stack trace in HTTP response |

## Scalability and trade-offs

The application can run multiple replicas against one database. The inventory row is a contention hotspot for popular SKUs; measure contention before introducing partitioning or reservations across warehouses. Offset pagination is bounded but may be slow for deep pages; migrate to keyset pagination if needed. The demo does not implement stock replenishment, multi-item carts, payments, reservation expiry, event relay, tenant isolation beyond per-subject ownership or real deployment infrastructure.
