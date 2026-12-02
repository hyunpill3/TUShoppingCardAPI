# AGENTS.md

Rules for any coding agent working in this repository. [SPEC.md](SPEC.md) is the source of truth for behavior. If this file and SPEC.md disagree, stop and ask.

## Coding conventions

- Java 21 and Spring Boot 3. Build with the Maven wrapper (`./mvnw`).
- Use constructor injection. Do not use field injection.
- Use Java `record`s for request/response DTOs and event payloads.
- Never expose JPA entities through the API. Map them to DTOs in the controller layer.
- Use Bean Validation annotations on request DTOs.
- Keep classes small and names explicit. Add no interfaces with a single implementation, except `EventPublisher`.
- Do not add dependencies beyond the documented stack without asking first.

## Architecture boundaries

```
Controller ──► ShoppingCartService ──► Repositories ──► Entities
                        │
                        └─► OutboxEvent repository

OutboxPublisher ──► OutboxEvent repository, EventPublisher
```

- **Controllers:** HTTP mapping, validation and DTO mapping only. No business rules and no repository access.
- **ShoppingCartService:** all business rules and all transaction boundaries for cart changes. Writes outbox events.
- **Repositories:** Spring Data JPA interfaces only.
- **Entities:** `Cart` is the aggregate root. Change `CartItem`s only through `Cart`.
- **OutboxPublisher:** the only class that calls `EventPublisher`.
- Exceptions are mapped to HTTP status codes in one global exception handler.

Package layout under `com.example.shoppingcart`:

| Package | Contents |
|---|---|
| `controller` | REST controllers, global exception handler |
| `service` | `ShoppingCartService` |
| `repository` | `CartRepository`; `CartItemRepository` (read-only: no save or delete methods) |
| `entity` | `Cart`, `CartItem` |
| `dto` | Request and response records |
| `event` | Event envelope and payloads, `EventPublisher`, logging implementation |
| `outbox` | `OutboxEvent`, its repository, `OutboxPublisher` |
| `config` | Spring configuration (`@EnableScheduling`) |

## Business rules

The A-n labels refer to the assumptions in [SPEC.md § 1](SPEC.md#1-functional-requirements).

- The first `POST` for a `cartId` creates the cart (A-2).
- Adding a product that is already in the cart increases its quantity. Never create a second line for the same product (A-1).
- `quantity <= 0` → `400`. Nothing is persisted (A-6).
- `DELETE` removes the whole line (A-7). If the product is not in the cart → `404` (A-5).
- The client supplies `unitPrice`. There is no catalog or inventory lookup (A-8).
- Re-adding an existing product keeps the stored `unitPrice` and ignores the request's price (D-1).
- `GET` on an unknown cart returns `200` with an empty list and does not create the cart (D-2).
- `POST` always returns `200` with the full cart, including `lineTotal` and `total` (D-3).
- Validation limits are defined in SPEC.md § 5 (D-4), including the 1000 maximum for the resulting quantity.
- Errors are returned as Spring `ProblemDetail` (D-7).
- Follow the decisions in SPEC.md § 10. If something is not covered there, ask, or flag the choice clearly.

## Monetary calculation rules

- Use `BigDecimal` for all money. Never use `double` or `float`, including in DTOs, entities, events and tests.
- Create `BigDecimal` from strings or JSON, never from `double` literals (`new BigDecimal("19.99")`, not `new BigDecimal(19.99)`).
- Compare with `compareTo`, not `equals` (`equals` is scale-sensitive).
- Line total = `unitPrice × quantity`. Cart total = sum of line totals. No rounding should be needed. If any division is introduced, specify the scale and `RoundingMode` explicitly.
- Store prices in a `DECIMAL` column with an explicit precision and scale.

## Database transaction requirements

- Each service method that changes a cart is `@Transactional`. In one transaction, it changes the cart and inserts exactly one outbox row.
- Read-only service methods use `@Transactional(readOnly = true)`.
- Never call `EventPublisher` inside a request transaction.
- `Cart` has a `@Version` field. An optimistic-lock failure, or a duplicate key when two requests create the same cart, maps to `409` (D-5).
- Every add or remove must increment the cart version, and the event's `version` must equal the version that was persisted (D-6).
  - JPA does not increment the parent's `@Version` when only child `CartItem`s change. `Cart.addItem` and `Cart.removeItem` solve this by updating `updatedAt`. Always change items through these methods.
  - The new version value is only visible after a flush. Flush before reading `cart.getVersion()` for the outbox event.
- Do not use `@TransactionalEventListener` or in-memory application events as a replacement for the outbox.

## Outbox publishing requirements

- `OutboxPublisher` is a `@Scheduled` component. It runs in its own transaction(s), separate from requests.
- Read unpublished rows (`published_at IS NULL`) ordered by `id`.
- Set `published_at` only after `EventPublisher.publish` returns successfully.
- Use a fixed delay of 1 second and a batch size of 100 (D-8).
- On the first publish failure, stop the batch. That row and all later rows stay unpublished. Rows published earlier in the batch stay marked (D-8).
- Do not delete outbox rows.
- Assume at-least-once delivery. Every event carries a unique `eventId`.

## Testing expectations

- Use JUnit 5 and Spring Boot Test. Use MockMvc for HTTP-level tests.
- Cover every acceptance criterion in SPEC.md § 9.
- Tests must use their own database (for example in-memory H2), not the application's file database at `./data/cartdb` (D-9).
- `src/test/resources/application.properties` already sets up an in-memory H2 database for tests. Keep it that way.
- Run `./mvnw test` after every change. Report failures honestly, with their output.
- Never describe something as tested unless the tests were actually run and passed.

## Scope and time constraints

- The total time budget is 90 minutes. Prefer a small, working, tested solution over completeness.
- In scope: list, add and remove items; persistence; outbox-based events with a logging publisher.
- Out of scope: authentication, users, product catalog, inventory, checkout, a real message broker, multi-instance publishing, quantity decrease, request idempotency.
- Keep README.md, SPEC.md and AI_LOG.md consistent with the code.
