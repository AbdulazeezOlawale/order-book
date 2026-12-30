# Order book

A thread-safe, in-memory order book built with Java 21, Spring Boot 4.2.1 and `ConcurrentHashMap`. It stores buy and sell orders, lets you update quantities and cancel orders, and nothing more.

Storing an order is easy. Keeping the data correct while many threads change it at once is the real problem. I built this to learn concurrency, not to ship another CRUD app. There is no database, no message queue, and no production exchange logic. The tests simulate 1,000 jobs across 20 workers and check that the count still adds up.

## The problem

Two threads read the same quantity, each subtract one, and both write back. The result should be 8; it is 9. One update vanished.

| Time | Thread A | Thread B | Quantity |
|------|----------|----------|----------|
| t1 | reads 10 | — | 10 |
| t2 | — | reads 10 | 10 |
| t3 | writes 9 | — | 9 |
| t4 | — | writes 9 | 9 |

This is a lost update. A thread-safe map does not make a multi-step workflow thread-safe by itself. I illustrate it here; no test reproduces this exact interleaving because it is too fragile to assert on.

## What I built

`InMemoryOrderRepository` holds orders in a `ConcurrentHashMap`. `OrderBookService` sits on top and validates input. `OrderController` exposes REST endpoints.

```mermaid
graph TD
    Client["HTTP client"] -->|REST JSON| Controller[OrderController]
    Controller -->|calls| Service[OrderBookService]
    Service -->|validates + persists| Repository[InMemoryOrderRepository]
    Repository <--> Map[(ConcurrentHashMap)]
    Service -.-> OrderNotFoundException
    Controller -.-> GlobalExceptionHandler[GlobalExceptionHandler]
```

Endpoints:

| Method | Path | Does |
|--------|------|------|
| POST | `/api/orders` | Create an order |
| GET | `/api/orders` | List all orders |
| GET | `/api/orders/{id}` | Get one order |
| PATCH | `/api/orders/{id}/quantity` | Set quantity |
| DELETE | `/api/orders/{id}` | Cancel an order |
| GET | `/api/orders/count` | Count orders |

## Why it's built this way

**`ConcurrentHashMap` over `HashMap`.** `HashMap` is not thread-safe and will corrupt itself under concurrent writes. `ConcurrentHashMap` locks only the bucket being touched, so reads and writes can proceed in parallel without a global lock.

**Immutable orders.** `Order` is a `record` with no setters. Once created, its fields cannot change. `withQuantity` returns a *new* `Order` instead of mutating the old one, so no reader ever sees a half-written object.

**Atomic map operations.** `save` uses `putIfAbsent`, which inserts only if the key is absent and returns the previous value. Two threads racing to create the same order ID both call `putIfAbsent`; exactly one gets `null` back and wins. `updateQuantity` uses `computeIfPresent`, which reads and writes inside a single atomic step so the quantity update cannot be lost to an interleaved read.

**Separate "not found" from "bad input".** The service throws `OrderNotFoundException` for missing orders and `IllegalArgumentException` for invalid input. The exception handler maps them to 404 and 400 respectively instead of lumping both into 404.

**Why a thread-safe map is not enough.** `ConcurrentHashMap` guarantees that one call is atomic. It does not guarantee that two calls together are atomic. If you read an order, change it locally, and write it back, another thread can sneak in between your read and your write. That is why `updateQuantity` uses `computeIfPresent` instead of `findById` followed by `save`.

## 1,000 jobs, 20 workers

`OrderBookConcurrencyTest` submits 1,000 order-creation jobs to a fixed pool of 20 threads. A job is not a thread: at most 20 run at once while the rest wait in the queue. A `CountDownLatch` holds every worker at the starting line until all are ready, then releases them together to maximise contention.

The test creates orders with unique IDs, so every `putIfAbsent` should succeed. It asserts that the repository count equals 1,000 and that `findAll()` returns 1,000 orders.

`OrderBookRaceConditionTest` covers the trickier cases:

| Test | What it checks |
|------|----------------|
| Duplicate ID creation | 50 threads race to create the same order ID; exactly one `putIfAbsent` wins |
| Concurrent updates | 100 threads set the same order's quantity to 7; final quantity is 7 |
| Create and delete | 20 creators and 10 deleters run together; count stays between 0 and created |
| Reads during writes | 10 writers and 10 readers run together; readers never see corrupted state |
| Unique ID stress | 1,000 threads create unique IDs; every `Future.get()` returns true and count matches |

`get()` on each `Future` matters. The first version of this test discarded `Future` objects, so an assertion failure inside a worker thread was swallowed and the test passed anyway. Now every worker result is collected.

## Test results

Command:

```bash
./mvnw test
```

Full suite, one run:

```
Tests run: 7, Failures: 0, Errors: 0, Skipped: 0
```

`OrderBookRaceConditionTest` run five times, fresh each time:

| Run | Jobs | Workers | Expected | Actual | Status |
|-----|------|---------|----------|--------|--------|
| 1 | 1,000 | 20 | 1,000 | 1,000 | pass |
| 2 | 1,000 | 20 | 1,000 | 1,000 | pass |
| 3 | 1,000 | 20 | 1,000 | 1,000 | pass |
| 4 | 1,000 | 20 | 1,000 | 1,000 | pass |
| 5 | 1,000 | 20 | 1,000 | 1,000 | pass |

Environment: Java 21.0.12, Apache Maven 3.10.2, date 2026-12-30.

A passing test is evidence, not proof that no race conditions exist. These tests simulate load; they do not bench it, and they cannot catch every possible interleaving. This is a learning project, not a production exchange.

## Run it yourself

Requirements: Java 21 and Maven (or the included `mvnw`).

Start:

```bash
./mvnw spring-boot:run
```

Test:

```bash
./mvnw test
```

Run only the concurrency tests:

```bash
./mvnw test -Dtest='OrderBook*Test'
```

curl examples:

```bash
# Create an order
curl -X POST http://localhost:8080/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"userId":"alice","side":"BUY","price":100.00,"quantity":10}'

# List orders
curl http://localhost:8080/api/orders

# Get one order
curl http://localhost:8080/api/orders/<order-id>

# Update quantity
curl -X PATCH http://localhost:8080/api/orders/<order-id>/quantity \
  -H 'Content-Type: application/json' \
  -d '{"quantity":7}'

# Cancel an order
curl -X DELETE http://localhost:8080/api/orders/<order-id>

# Count orders
curl http://localhost:8080/api/orders/count
```

Replace `<order-id>` with an ID returned by the create endpoint.

## What I learned

I learned that `ConcurrentHashMap` is not a magic wand. It protects individual map operations, not sequences of them. If I had implemented `updateQuantity` as "read the order, build a new one, call `save`", two threads could both read the same quantity and one update would vanish. `computeIfPresent` avoids that because the read and write happen inside one atomic step.

I learned that tests can lie to you. Discarding `Future` objects meant worker-thread assertion failures disappeared silently. Collecting every `Future` and calling `get()` turned a lying test into an honest one.

I learned that "not found" and "bad input" are different problems and deserve different HTTP status codes. Lumping them together under 404 is lazy and makes debugging harder.

I learned that immutable data structures remove an entire class of bugs. Once an `Order` exists, nobody can change its fields behind another reader's back.

## Limitations and next steps

Finished: in-memory storage, create/read/update/cancel, input validation, exception mapping, concurrency tests.

Planned, not started: persistence to a database, matching engine for buy/sell orders, order cancellation by user, pagination for the list endpoint, authentication, and a real benchmark instead of a simulation.

Done is done; planned work stays planned until I write it.
