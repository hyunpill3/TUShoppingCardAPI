# Shopping Cart API

A small Java REST service that models a shopping cart, built for a 90-minute technical assessment. It lists, adds and removes cart items, stores them in a file-based H2 database, and emits events for downstream services through a transactional outbox.

More detail: [SPEC.md](SPEC.md) (behavior and decisions), [AGENTS.md](AGENTS.md) (rules for coding agents), [AI_LOG.md](AI_LOG.md) (how AI was used).

## How to run

Requires **JDK 21**. Maven does not need to be installed, because the wrapper downloads it. If `java -version` shows another version, point `JAVA_HOME` at a JDK 21 first.

```bash
./mvnw spring-boot:run
```

On Windows without Git Bash, use `mvnw.cmd spring-boot:run`. The app listens on port 8080 and stores data in `./data/cartdb` (git-ignored), so carts survive restarts.

## How to run tests

```bash
./mvnw test
```

`CartApiTest` covers six cases:
- add → list → remove over HTTP
- adding an item writes exactly one outbox row
- the publisher marks events as published
- re-adding a product increases its quantity and keeps the original price
- an invalid quantity (≤ 0, or a total above 1000) returns `400` and changes nothing
- removing a product that isn't in the cart returns `404`

Tests use an in-memory H2 database.

## API

| Method | Path | Success | Errors |
|---|---|---|---|
| `GET` | `/carts/{cartId}/items` | `200` with the cart (an empty list for an unknown cart) | `400` for an invalid `cartId` |
| `POST` | `/carts/{cartId}/items` | `200` with the updated cart | `400` for a validation failure, `409` for a concurrent change |
| `DELETE` | `/carts/{cartId}/items/{productId}` | `204` | `404` if the product is not in the cart, `409` for a concurrent change |

Errors are returned as RFC 9457 `application/problem+json`.

### curl examples

Add an item. The first add creates the cart.

```bash
curl -X POST http://localhost:8080/carts/cart-1/items -H "Content-Type: application/json" -d '{"productId":"sku-1","quantity":2,"unitPrice":19.99}'
```

```json
{"cartId":"cart-1","items":[{"productId":"sku-1","quantity":2,"unitPrice":19.99,"lineTotal":39.98}],"total":39.98}
```

Add the same product again. The quantity increases and the original price is kept.

```bash
curl -X POST http://localhost:8080/carts/cart-1/items -H "Content-Type: application/json" -d '{"productId":"sku-1","quantity":1,"unitPrice":5.00}'
```

List the items:

```bash
curl http://localhost:8080/carts/cart-1/items
```

Remove an item (returns `204`, or `404` if it isn't in the cart):

```bash
curl -i -X DELETE http://localhost:8080/carts/cart-1/items/sku-1
```

Validation error example (`quantity` of 0):

```json
{"type":"about:blank","title":"Bad Request","status":400,"detail":"Validation failure","instance":"/carts/cart-1/items"}
```

## Events

The event types are `CartItemAdded` and `CartItemRemoved`. Within about a second of each change, `LoggingEventPublisher` logs a line like this:

```
Event published: type=CartItemAdded eventId=5446f262-… cartId=cart-1 occurredAt=2026-12-02T21:25:17Z payload={"productId":"sku-1","quantityAdded":2,"resultingQuantity":2,"unitPrice":19.99}
```

How the events get there:

1. `ShoppingCartService` changes the `cart_item` row and inserts an `outbox_event` row in **the same transaction**. Either both are committed or neither is.
2. `OutboxPublisher` (`@Scheduled`, every 1 s) reads up to 100 unpublished rows in `id` order and passes each to `EventPublisher`. It then sets `published_at`.
3. If publishing an event fails, the batch stops and that event is retried on the next run. This keeps the order.

Delivery is **at-least-once**. A crash after publishing but before the commit republishes the event, so consumers must deduplicate by `eventId`.

## Assumptions

The employer's requirements were: list, add and remove items; persist the data; emit events for downstream services. My own assumptions:

- Adding a product that is already in the cart increases its quantity, and **keeps the original price**.
- A cart is created by its first add. A cart has no row of its own: it is its set of items. `GET` on an unknown cart returns an empty cart.
- Removing a product removes the whole line. Removing a product that isn't in the cart returns `404`.
- Validation: `quantity` 1–1000 (also the maximum after adding); IDs are 1–64 characters of `[A-Za-z0-9_-]`; `unitPrice >= 0` with at most 2 decimals.
- Money is `BigDecimal` with one implicit currency. The client supplies `unitPrice`, because there is no product catalog.
- Authentication, users, catalog, inventory and checkout are out of scope.

## Design and trade-offs

| Choice | Why | Cost |
|---|---|---|
| Transactional outbox | Events can't be lost or published for changes that rolled back. | An extra table, about 1 s of delay, possible duplicates. |
| Polling publisher (`@Scheduled`) | No extra infrastructure. | Polling load. Safe only with **one** app instance. |
| One entity, `CartItem`, keyed by `(cartId, productId)` | The simplest model. The primary key enforces "one line per product". | There is nowhere to put cart-level data (owner, status, cart version). |
| Optimistic lock (`@Version`) per line, `409` on conflict | Prevents lost quantity updates without database locks. | Clients must retry. Changes to different lines of the same cart aren't serialized. |
| Stop the batch on publish failure | Keeps events in order. | One event that always fails blocks all later events. |
| H2 file + `ddl-auto=update` | Persistent and needs no setup. | No real schema migrations. |
| `EventPublisher` takes the `OutboxEvent` entity | Avoids an extra envelope type. | Ties the publisher interface to the persistence model. |

## Project structure

```
src/main/java/com/example/shoppingcart
├── ShoppingCartApplication.java   (@EnableScheduling)
├── controller/   CartController (REST, validation, 409 mapping)
├── service/      ShoppingCartService (rules, transactions, outbox writes)
├── repository/   CartItemRepository
├── entity/       CartItem, CartItemId
├── dto/          AddItemRequest, CartResponse
├── event/        CartItemAdded, CartItemRemoved, EventPublisher, LoggingEventPublisher
└── outbox/       OutboxEvent, OutboxEventRepository, OutboxPublisher
```

The stack is Java 21, Spring Boot 3.5 (Web, Data JPA, Validation), H2, JUnit 5 and Spring Boot Test, built with Maven.

## Future improvements

- **A real broker.** A Kafka or RabbitMQ `EventPublisher`, keyed by `cartId` to keep the order per cart.
- **Multiple instances.** `SELECT … FOR UPDATE SKIP LOCKED`, ShedLock, or CDC (Debezium) in place of polling.
- **Outbox maintenance.** Clean up published rows and add a dead-letter path for events that always fail.
- **Event metadata.** A cart-level version (needs a `Cart` entity) so consumers can detect gaps, plus an event schema version.
- **Idempotent `POST`.** An `Idempotency-Key` header, so retries don't add the quantity twice.
- **API features.** A `PATCH` to change quantities, checkout (the event payment would react to), multi-currency, and catalog-owned prices.
- **More tests.** The `409` behavior, the publisher stopping on failure, and the ID and price validation rules (these were only checked by hand with curl, or not at all).
- **Schema migrations.** Flyway or Liquibase, plus authentication.
