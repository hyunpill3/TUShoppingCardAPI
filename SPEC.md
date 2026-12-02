# Shopping Cart API – Specification

> **Status: design phase.** Nothing in this document is implemented or tested yet.
> Design decisions are referenced as **D-n** and listed in [§ 10](#10-design-decisions).

## 1. Functional requirements

### Employer requirements

| ID | Requirement |
|---|---|
| ER-1 | Expose an API to list the items in a cart. |
| ER-2 | Expose an API to add an item to a cart. |
| ER-3 | Expose an API to remove an item from a cart. |
| ER-4 | Persist the data in some form. |
| ER-5 | Emit events for downstream services such as payment processing and analytics. |
| ER-6 | Implement it in Java, within about 90 minutes. |

### Assumptions (mine, not the employer's)

| ID | Assumption |
|---|---|
| A-1 | Adding a product that is already in the cart increases its quantity. |
| A-2 | The first `POST` for a `cartId` creates that cart. |
| A-3 | Authentication and user management are out of scope. |
| A-4 | Monetary values use `BigDecimal`, never `double` or `float`. |
| A-5 | Removing a product that is not in the cart returns `404`. |
| A-6 | A quantity ≤ 0 returns `400`. |
| A-7 | Removing a product removes the entire cart item, whatever its quantity. |
| A-8 | Product catalog, inventory management and checkout are out of scope. The client supplies `unitPrice` when adding an item. |

## 2. Data model and relationships

```
CART 1 ──── * CART_ITEM

CART                        CART_ITEM                          OUTBOX_EVENT
- id VARCHAR(64) PK         - id UUID PK                       - id BIGINT identity PK (publish order)
  (= client cartId)         - cart_id FK → CART.id             - event_id UUID, unique
- version BIGINT            - product_id VARCHAR(64)           - event_type VARCHAR(50)
  (@Version)                - quantity INT                     - cart_id VARCHAR(64)
- created_at                - unit_price NUMERIC(19,2)         - cart_version BIGINT
- updated_at                - created_at                       - payload CLOB (JSON text)
                            UNIQUE (cart_id, product_id)       - created_at (= envelope occurredAt)
                                                               - published_at (null = unpublished)
                                                               INDEX (published_at, id)
```

Timestamps are `TIMESTAMP WITH TIME ZONE` (Java `Instant`, UTC).

- `Cart` is the aggregate root. `CartItem` rows are changed only through their `Cart`.
- `(cart_id, product_id)` is unique, so there is one line per product per cart (A-1).
- `CART.version` is used for optimistic locking (D-5). It is also the `version` in events (D-6). A new cart starts at version `0`. Every successful add or remove increases it by one. Each item change also updates `CART.updated_at`, which makes the cart row itself change, so Hibernate increments the version even when only items changed.
- `CART.id` is the client-supplied `cartId`, not a UUID, because clients choose cart IDs (D-4). `CART_ITEM.id` and `OUTBOX_EVENT.event_id` are UUIDs.
- `OUTBOX_EVENT.id` is a sequential number rather than a UUID, because publishing follows its order. `cart_version` stores the envelope `version`. The envelope is assembled from the columns, and `payload` holds only the type-specific part.
- "Published" is tracked by `published_at` alone: `null` means unpublished. The `(published_at, id)` index supports the publisher's query.
- Line and cart totals are calculated when needed, not stored.
- `OUTBOX_EVENT` has no foreign key to `CART`. It is an append-only log.
- The database is H2 in file mode, stored at `./data/cartdb` (`jdbc:h2:file:./data/cartdb`). The `data/` directory is git-ignored (D-9).

## 3. API

Base path: `/carts/{cartId}/items`. Request bodies are JSON. Successful responses are `application/json`. Error responses are `application/problem+json` (D-7).

`GET` and `POST` return the same cart representation (D-3):

```json
{
  "cartId": "cart-1",
  "items": [
    { "productId": "sku-1", "quantity": 2, "unitPrice": 19.99, "lineTotal": 39.98 }
  ],
  "total": 39.98
}
```

- `lineTotal = unitPrice × quantity`
- `total` = the sum of all `lineTotal` values. For an empty cart it is `0.00`.

### 3.1 List items: `GET /carts/{cartId}/items`

- Returns `200` with the cart.
- An unknown `cartId` returns `200` with `"items": []` and `"total": 0.00`. The cart is **not** created (D-2).

### 3.2 Add item: `POST /carts/{cartId}/items`

Request:

```json
{ "productId": "sku-1", "quantity": 2, "unitPrice": 19.99 }
```

- If the cart does not exist, it is created (A-2).
- If the product is not in the cart, a new line is created with the given `unitPrice`.
- If the product is already in the cart, `quantity` is added to the existing quantity (A-1). The stored `unitPrice` is **kept**, and the `unitPrice` in the request is ignored (D-1).
- Returns `200` with the updated cart in both cases (D-3).

### 3.3 Remove item: `DELETE /carts/{cartId}/items/{productId}`

- Removes the whole cart item (A-7).
- Returns `204 No Content` with no body.
- Returns `404` if the product is not in the cart (A-5). An unknown `cartId` also returns `404`, because the product cannot be in a cart that does not exist.

### 3.4 Error response example

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "quantity must be between 1 and 1000",
  "instance": "/carts/cart-1/items"
}
```

## 4. HTTP status codes

| Status | When |
|---|---|
| `200 OK` | Successful `GET` or `POST`. |
| `204 No Content` | Successful `DELETE`. |
| `400 Bad Request` | Validation failure (§ 5) or malformed JSON. |
| `404 Not Found` | `DELETE` of a product that is not in the cart, including an unknown cart. |
| `409 Conflict` | Concurrent modification of the same cart: an optimistic-lock failure, or two requests creating the same new cart at the same time (D-5). The client may retry. |

## 5. Validation rules (D-4)

| Field | Rule |
|---|---|
| `cartId` (path) | 1–64 characters, matching `[A-Za-z0-9_-]+`. |
| `productId` (body and path) | Required. 1–64 characters, matching `[A-Za-z0-9_-]+`. |
| `quantity` | Required. Integer from `1` to `1000` (A-6). |
| `unitPrice` | Required. `BigDecimal`, `>= 0`, at most 2 decimal places. |
| Currency | One implicit currency. The API has no currency field. |

- When a request adds to an existing line, the resulting quantity must also be at most `1000`. Otherwise the request returns `400`.
- Validation failures return `400` and change no state.

## 6. Domain event schemas

### Envelope (all events)

```json
{
  "eventId": "6f1d7c1e-…",
  "type": "CartItemAdded",
  "cartId": "cart-1",
  "occurredAt": "2026-12-02T10:15:30Z",
  "version": 3,
  "payload": { }
}
```

| Field | Meaning |
|---|---|
| `eventId` | UUID, unique per event. Consumers use it to deduplicate. |
| `type` | `CartItemAdded` or `CartItemRemoved`. |
| `cartId` | The cart concerned. Also the ordering key. |
| `occurredAt` | UTC timestamp of the change. |
| `version` | The cart's version after the change (D-6). Consumers can use it to detect gaps or out-of-order events for a cart. |
| `payload` | Type-specific data. |

### Payloads (D-6)

`CartItemAdded`:

```json
{ "productId": "sku-1", "quantityAdded": 2, "resultingQuantity": 5, "unitPrice": 19.99 }
```

`unitPrice` is the price stored on the cart line. When an existing line is increased, this is the original price (D-1), not the price in the request.

`CartItemRemoved`:

```json
{ "productId": "sku-1", "removedQuantity": 5 }
```

## 7. Transactional outbox behavior

1. Each cart mutation (add or remove) runs in **one** database transaction. That transaction:
   - loads or creates the cart,
   - applies the change and increments the cart version,
   - inserts exactly one `OUTBOX_EVENT` row with `published_at = null`.
2. If the transaction rolls back, for example on validation or a `409`, neither the cart change nor the event is persisted.
3. The request transaction never calls `EventPublisher`.
4. A scheduled `OutboxPublisher` runs with a **fixed delay of 1 second** and handles a **batch of up to 100 rows** per run (D-8). It runs in its own transaction, separate from requests. On each run it:
   - selects unpublished rows ordered by `id`,
   - calls `EventPublisher.publish(...)` for each row,
   - sets `published_at` after the call succeeds.
5. If publishing a row fails, the publisher **stops the batch** (D-8). That row and every row after it stay unpublished and are retried on the next run. Rows published before the failure stay marked as published. This keeps the order, but one permanently failing event blocks all later events.
6. `EventPublisher` is an interface. The only implementation for now writes the event to the application log.

## 8. Event delivery guarantees

- **At-least-once.** A crash between publishing and setting `published_at` causes the event to be published again. Consumers must be idempotent and deduplicate by `eventId`.
- **No lost events.** An event is persisted exactly when its cart change is committed.
- **Ordering.** Events are published in outbox `id` order, and a failure stops the batch. With a single publisher instance this preserves the order per cart. Consumers can also check `version`. Multiple instances are not supported (see README, Limitations).
- **Latency.** An event is published about one poll interval (around 1 s) after the commit, assuming no failures.

## 9. Acceptance criteria

The application is accepted when automated tests show that:

- [ ] Adding, listing and removing an item works end-to-end over HTTP.
- [ ] The first `POST` for an unknown `cartId` creates the cart.
- [ ] Adding a product that is already in the cart increases its quantity instead of creating a second line, and keeps the original `unitPrice`.
- [ ] `GET` and `POST` responses contain correct `lineTotal` and `total` values.
- [ ] `GET` for an unknown `cartId` returns `200` with an empty item list.
- [ ] `quantity <= 0`, `quantity > 1000` and invalid `productId` or `unitPrice` values return `400`, and no cart or outbox row is written.
- [ ] Removing a product that is not in the cart returns `404`.
- [ ] Each successful add or remove writes exactly one outbox event of the correct type, with the cart's new `version`.
- [ ] The publisher passes unpublished events to `EventPublisher` in `id` order and marks them as published.
- [ ] If `EventPublisher` fails, that event and all later events stay unpublished.
- [ ] Data survives an application restart (H2 file mode). This can be verified manually.
- [ ] `./mvnw test` passes.

## 10. Design decisions

| ID | Question | Decision | Trade-off accepted |
|---|---|---|---|
| D-1 | A product is re-added with a different `unitPrice`. | Keep the existing price. Only the quantity increases. | The new price is silently ignored. |
| D-2 | `GET` for an unknown `cartId`. | `200` with an empty list. The cart is not created. | It does not distinguish "never used" from "empty". |
| D-3 | `POST` response. | Always `200` with the full cart, including `lineTotal` and `total`. Same shape as `GET`. | No `201` for new lines. Simpler for clients. |
| D-4 | Validation limits. | Quantity 1–1000. IDs 1–64 characters of `[A-Za-z0-9_-]`. `unitPrice >= 0` with at most 2 decimal places. One implicit currency. | No multi-currency support. |
| D-5 | Concurrent modifications. | Optimistic locking with `@Version` on `Cart`. A conflict returns `409`. | The client must retry on `409`. |
| D-6 | Meaning of the event `version` field. Payloads. | The cart version after the change. Payloads as in § 6. | There is no event schema version yet. |
| D-7 | Error response format. | Spring `ProblemDetail` (RFC 9457). | Less control over the shape. |
| D-8 | Publisher failure handling and settings. | Stop the batch at the first failure. Fixed delay 1 s. Batch size 100. | One failing event blocks all later events (no dead-letter handling). |
| D-9 | H2 file location. | `./data/cartdb`, git-ignored. | Relative to the working directory. |
