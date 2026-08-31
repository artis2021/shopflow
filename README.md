# ShopFlow

ShopFlow is an e-commerce checkout backend built around two hard invariants:

1. **Never oversell a product.** Concurrent orders can never drive stock below
   zero or sell the same unit twice.
2. **Never double-charge a customer.** A payment carries an idempotency key, and
   the same key charges exactly once even when requests repeat or race.

The project shows how to hold those guarantees with correct concurrency control
and exact money handling, using PostgreSQL as the system of record and Redis as a
read cache.

## Tech stack

- Java 21, Spring Boot 3.3, Maven (single module)
- PostgreSQL for durable state, with Flyway migrations and seed data
- Redis (Lettuce) as a write-through read cache for the product catalog
- Spring Data JPA with optimistic locking (`@Version`)
- springdoc-openapi (Swagger UI), Spring Boot Actuator, Micrometer, Prometheus
- Testing with JUnit 5 and Testcontainers (PostgreSQL and Redis)

## Architecture overview

```mermaid
flowchart LR
    client[Client] --> api[REST controllers]
    api --> product[ProductService]
    api --> order[OrderService]
    api --> saga[CheckoutSaga]
    saga --> order
    saga --> payment[PaymentService]
    order --> payment
    product --> redis[(Redis cache)]
    product --> pg[(PostgreSQL)]
    order --> pg
    payment --> pg
    order --> outbox[Outbox table]
    payment --> outbox
    outbox --> poller[OutboxPublisher]
    poller --> pg
```

PostgreSQL is the source of truth. Redis accelerates catalog reads. The outbox
table records lifecycle events in the same transaction as each state change, and
a poller drains it.

## Order state machine

The order lifecycle is a guarded state machine. One place, `OrderStateMachine`,
defines the allowed transitions, and every state change routes through it, so an
illegal move (for example paying an order twice) is rejected consistently.

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PAID: pay
    CREATED --> CANCELLED: cancel
    PAID --> FULFILLED: fulfill
    PAID --> CANCELLED: cancel or refund
    FULFILLED --> [*]
    CANCELLED --> [*]
```

## How the invariants hold

### Optimistic locking prevents overselling

Each `Product` has a `@Version` column. Reserving stock reads the product,
decrements its stock in memory, and saves. Hibernate writes the update with a
`WHERE version = ?` clause. If a concurrent transaction already committed a change
to that row, the version no longer matches, the update touches zero rows, and the
write fails with an optimistic lock exception. A bounded, jittered retry helper
then re-runs the whole reservation against fresh state. On the retry the losing
request reads the reduced stock and, if nothing is left, returns a clean 409
instead of overselling.

The key insight: every optimistic conflict corresponds to a real committed stock
change, so the number of retries a request needs is bounded by how many units get
taken while it races. Stock can never go negative because the in-memory guard
rejects a decrement past zero and the version check rejects any write built on
stale stock.

### The idempotency key prevents double-charging

The `payments.idempotency_key` column carries a UNIQUE constraint. Paying an order
works like this:

1. If a payment already exists for the key, return it unchanged. That stored row
   is the idempotency response, so an identical replay returns an identical body.
2. Otherwise insert a new payment row and flush immediately.
3. If a concurrent request with the same key already inserted, the flush hits the
   unique constraint, the transaction rolls back, and the request reads and
   returns the winner's payment.

The database constraint, not application checking alone, is what guarantees a
single charge. The insert also runs before the order transitions to PAID, so a
late duplicate fails on the key rather than on the state machine guard.

### Write-through cache strategy and invalidation

Reads of a single product by id go through Redis. The strategy is:

- **Read miss:** load from PostgreSQL, populate the cache, return the value
  (read-through). Concurrent misses for the same id serialize on a per-key stripe
  lock and re-check the cache, so only the first request hits the database
  (single-flight stampede protection).
- **Create and update:** write PostgreSQL first, then push the fresh value into
  Redis (write-through). Writing the database first means a failed write never
  leaves a stale value behind.
- **Delete:** remove the row, then delete the cache key (invalidate).
- **Stock changes from orders:** invalidate the cache key after the transaction
  commits, rather than write through. Evicting only after commit closes the race
  where a concurrent reader could repopulate the cache with a pre-commit value.

A short time to live bounds the blast radius of any missed invalidation. The list
endpoint reads from the database directly, because a cached whole-collection view
would need invalidation on every single product change.

### Optimistic versus pessimistic locking

ShopFlow uses optimistic locking for stock because product rows are read heavily
and, in the common case, written with low contention per row. Optimistic locking
lets readers and non-conflicting writers proceed without holding row locks.

Pessimistic locking (`SELECT ... FOR UPDATE`) would serialize every writer on the
row for the whole transaction, even when there is no real conflict, and it invites
lock-wait timeouts under fan-out load. It optimizes the rare contended case at the
cost of the common uncontended one, which is the wrong bias for a catalog. The
trade-off with optimistic locking is that extreme, sustained contention on one row
can exhaust the retry budget; for such hot items a queue or a single atomic
conditional update would be the next step.

## Advanced features

- **Checkout saga with compensation.** `CheckoutSaga` runs reserve, pay, and
  confirm as an orchestrated local saga. Each committed step registers a
  compensating action; a later failure unwinds them in reverse. If payment fails
  after stock is reserved, the compensation releases the stock and leaves no order
  PAID.
- **Transactional outbox.** Order lifecycle events (OrderCreated, OrderPaid,
  OrderCancelled) are written in the same transaction as the state change. A
  scheduled poller marks them published, giving at-least-once delivery.
- **Cache stampede protection.** Concurrent cache misses for the same product run
  a single database load behind a per-key lock.
- **Observability.** Micrometer counters for orders created, oversell rejections,
  optimistic retries, payment idempotency hits, and suppressed stampedes, exported
  at `/actuator/prometheus`. A servlet filter attaches a correlation id to every
  request and to the log MDC.
- **Quality gates.** JaCoCo coverage reports and ArchUnit layering tests run as
  part of the build.

Design decisions are recorded as ADRs in [`docs/adr`](docs/adr).

## Running locally

Start PostgreSQL and Redis:

```bash
docker compose up -d
```

Run the application:

```bash
mvn spring-boot:run
```

The API listens on `http://localhost:8080`. Explore it at
`http://localhost:8080/swagger-ui.html`. Metrics are at
`http://localhost:8080/actuator/prometheus`.

To run the whole stack in containers, build the image with the provided
`Dockerfile` and point it at the Compose services.

## Running the tests

The build separates fast unit tests from Testcontainers integration tests. Unit
tests run in the `test` phase; integration tests (named `*IT`) run in the `verify`
phase and start real PostgreSQL and Redis containers.

```bash
# Unit tests only
mvn test

# Full build including the concurrency and saga integration tests
mvn verify
```

`mvn verify` requires a working Docker environment and pulls the PostgreSQL and
Redis images on first run. If your Docker daemon rejects the default client API
version (some daemons such as OrbStack do), the build pins a compatible version;
override it with `-Dapi.version=...` if needed.

The crown-jewel tests:

- `NoOversellConcurrencyIT` fires many concurrent one-unit orders at a product
  with stock 1 and again with stock 5, and asserts that exactly the available
  stock sells, the rest receive a clean rejection, and stock ends at zero.
- `IdempotentPaymentIT` sends the same idempotency key twice and concurrently, and
  asserts exactly one payment row with one charge.
- `OrderStateMachineTest` asserts that illegal transitions are rejected.
- `CheckoutSagaCompensationIT` fails payment after reservation and asserts the
  stock is released and no order is left PAID.

## API reference

| Method | Path | Description |
| ------ | ---- | ----------- |
| POST | `/api/products` | Create a product |
| GET | `/api/products/{id}` | Get a product by id (cache-first) |
| GET | `/api/products` | List all products |
| PUT | `/api/products/{id}` | Update a product |
| DELETE | `/api/products/{id}` | Delete a product |
| POST | `/api/orders` | Create an order and reserve stock |
| GET | `/api/orders/{id}` | Get an order by id |
| POST | `/api/orders/{id}/pay` | Pay an order (requires `Idempotency-Key` header) |
| POST | `/api/orders/{id}/cancel` | Cancel an order and restore stock |
| POST | `/api/orders/{id}/fulfill` | Fulfill a paid order |
| POST | `/api/checkout` | Reserve, pay, and confirm in one saga |

Errors use RFC 7807 `ProblemDetail` responses. Insufficient stock returns 409, an
illegal state transition returns 409, a missing resource returns 404, and a
payment amount that does not match the order total returns 422.

## License

MIT. See [LICENSE](LICENSE). Copyright Arti Sahu.
