# Shopping Cart API

> **Status: project skeleton.** The Maven project builds and starts, but no business logic is implemented yet. The features, API and events below describe the planned solution.

## Overview

A small Java REST service that models a shopping cart. It was built for a 90-minute technical assessment. The goal is clear reasoning and explicit trade-offs, not production readiness.

The detailed specification is in [SPEC.md](SPEC.md). Rules for coding agents are in [AGENTS.md](AGENTS.md). AI usage is recorded in [AI_LOG.md](AI_LOG.md).

## Features (planned)

- List the items in a cart.
- Add an item to a cart. The first add for a `cartId` creates the cart. Adding the same product again increases its quantity.
- Remove an item from a cart.
- Persist carts in a file-based H2 database.
- Emit domain events for downstream services through a transactional outbox.

## Requirements and assumptions

### Employer requirements

- Write the application in Java.
- Expose an API to list, add and remove cart items.
- Persist the data in some form.
- Emit events for downstream services such as payment processing and analytics.
- Spend no more than 90 minutes on it.

### My assumptions

- Adding the same product again increases its existing quantity.
- A cart is created automatically when the first item is added.
- Authentication and user management are out of scope.
- Monetary values use `BigDecimal`, never `double` or `float`.
- Removing a product that does not exist returns `404`.
- A quantity less than or equal to zero returns `400`.
- Removing a product removes the entire cart item.
- Product catalog, inventory management and checkout are out of scope. The client therefore supplies `unitPrice`.

### Design decisions

Key decisions are listed in [SPEC.md § 10](SPEC.md#10-design-decisions). The main ones:

- Re-adding a product keeps its original price.
- `GET` on an unknown cart returns `200` with an empty list.
- `POST` returns `200` with the full cart, including line totals and the cart total.
- Concurrent changes to a cart are handled with optimistic locking and return `409`.
- Errors use Spring `ProblemDetail`.

## Tech stack

- Java 21
- Spring Boot 3 (Web, Validation)
- Spring Data JPA
- H2 database in file mode
- JUnit 5 and Spring Boot Test
- Maven (through the Maven wrapper)

Spring Boot 3.5.16 with Maven 3.9.16. The direct dependencies are `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `h2` (runtime) and `spring-boot-starter-test` (test). There is no Lombok and no message broker.

## Project structure

```
src/main/java/com/example/shoppingcart
├── ShoppingCartApplication.java
├── controller/   REST endpoints, validation, error mapping
├── service/      business rules, transaction boundaries
├── repository/   Spring Data JPA repositories
├── entity/       Cart, CartItem (JPA)
├── dto/          API request/response records
├── event/        domain events, EventPublisher + logging implementation
├── outbox/       OutboxEvent entity/repository, scheduled OutboxPublisher
└── config/       Spring configuration (scheduling)
src/main/resources/application.properties   H2 file database at ./data/cartdb
src/test/resources/application.properties   in-memory H2 for tests
```

## Architecture overview

```
HTTP ──► CartController ──► ShoppingCartService ──┬─► Cart repository (Cart, CartItem)
                                                   └─► OutboxEvent repository    (same transaction)
                                                                │
          OutboxPublisher (@Scheduled) ── reads unpublished ────┘
                    │
                    └─► EventPublisher (interface) ──► logging implementation
```

The service has seven components:

1. **REST controller:** HTTP mapping, request validation and error responses.
2. **ShoppingCartService:** business rules and transaction boundaries.
3. **JPA repositories:** persistence.
4. **Cart and CartItem entities:** the cart aggregate.
5. **OutboxEvent entity and repository:** events waiting to be published.
6. **Scheduled OutboxPublisher:** polls the outbox and publishes events.
7. **EventPublisher interface:** has a logging implementation for now.

## API endpoint examples

These are planned requests. The full request and response formats are in [SPEC.md § 3](SPEC.md#3-api).

```bash
curl http://localhost:8080/carts/cart-1/items
```

```bash
curl -X POST http://localhost:8080/carts/cart-1/items -H "Content-Type: application/json" -d '{"productId":"sku-1","quantity":2,"unitPrice":19.99}'
```

```bash
curl -X DELETE http://localhost:8080/carts/cart-1/items/sku-1
```

Example response for `GET` and `POST`:

```json
{
  "cartId": "cart-1",
  "items": [
    { "productId": "sku-1", "quantity": 2, "unitPrice": 19.99, "lineTotal": 39.98 }
  ],
  "total": 39.98
}
```

## Event publishing approach

- Every cart change and its domain event are saved in **one database transaction**. The cart rows and an `outbox_event` row are committed together.
- A scheduled publisher reads unpublished outbox rows in order, passes each to `EventPublisher` and then marks it as published.
- The publisher polls every second and handles up to 100 events per run. If publishing an event fails, it stops the batch. This keeps the order, and the event is retried on the next run.
- Delivery is **at-least-once**. Consumers must deduplicate by `eventId`.
- Event types: `CartItemAdded` and `CartItemRemoved`. Each event carries the cart's `version` after the change, so consumers can detect gaps or out-of-order events.

**Why an outbox?** If events were published directly from the request, a crash or broker outage could leave the database and the event stream out of sync. The outbox removes that risk. The cost is one extra table, a publishing delay of up to one poll interval, and possible duplicate events.

## How to run the application

Requires JDK 21. Maven does not need to be installed, because the wrapper downloads it. If `java -version` shows a different version, point `JAVA_HOME` at a JDK 21 first.

```bash
./mvnw spring-boot:run
```

The application listens on port 8080. Data is stored in the H2 file `./data/cartdb`, which is git-ignored.

## How to run tests

```bash
./mvnw test
```

Tests use an in-memory H2 database, never `./data/cartdb`.

## Limitations and future improvements

- **Single publisher instance.** Several app instances would publish the same rows twice. Possible fixes: `SELECT … FOR UPDATE SKIP LOCKED`, a distributed lock (for example ShedLock), or change data capture (for example Debezium).
- **Logging only.** No real message broker is used. A Kafka or RabbitMQ `EventPublisher` would replace the logging implementation.
- **Outbox growth.** Published outbox rows are never cleaned up.
- **Poison events.** One event that always fails to publish blocks all later events. There is no dead-letter handling.
- **Client retries on conflict.** Concurrent changes to the same cart return `409`, and the client must retry.
- **Single currency.** Prices have no currency field.
- **No schema migrations.** Hibernate `ddl-auto=update` manages the schema. A real service would use Flyway or Liquibase.
- **Retries are not idempotent.** A retried `POST` adds the quantity twice. An `Idempotency-Key` header would fix this.
- **No quantity decrease.** Items can only be removed entirely. A `PATCH` endpoint could adjust the quantity.
- **Client-supplied prices.** The client provides prices, and the service trusts them. A product catalog should own prices.
- **No checkout.** Payment processing would normally react to a checkout event, which does not exist yet.
- **No authentication or authorization.**
