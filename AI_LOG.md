# AI Decision Log

How AI tools were used: what was asked, and what was accepted, changed or rejected.

| Step | What I asked | Accepted | Changed | Rejected & Why |
|---|---|---|---|---|
| 1 | Settle the open design decisions (OD-1 to OD-9, now D-1 to D-9 in SPEC.md § 10) | All nine recommended options | – | The listed alternatives, in favor of the recommended options. Trade-offs are recorded in SPEC.md § 10. |
| 2 | Scaffold a Spring Boot 3 / Java 21 project with Web, JPA, H2, Validation and Test | Project skeleton, Maven wrapper, H2 file config | Installed JDK 21 (only 17 was present). The AI generated the Maven wrapper because Maven was not installed. | Kafka, RabbitMQ, Redis, Lombok: not needed for the scope. |
| 3 | Implement the persistence model (`Cart`, `CartItem`, `OutboxEvent`) | Outbox table design: sequential `id` for order, UUID `eventId`, `published_at` as the published flag | The AI first claimed Boot defaults file-mode H2 to `create-drop`. Checking showed the default is `none` and no default user, so `ddl-auto=update` and `username=sa` are set explicitly. | – |
| 4 | Get to a working application: REST API, outbox publisher, three tests, README | Transactional outbox with `@Scheduled` publisher, logging `EventPublisher`, three `CartApiTest` cases | I replaced the `Cart` + `CartItem` model with one `CartItem` entity keyed by `(cartId, productId)`. As a result, the lock is per line (D-5) and the event `version` was dropped (D-6). | Flyway, extra tests and optional features: moved to README future improvements to stay within the time budget. |
| 5 | Review code, config and docs for anything unnecessary | Removed an unused getter, a redundant overflow check, a test-only repository query and a redundant test setting. Fixed stale SPEC references. | – | Narrowing the `409` handler and de-duplicating the 1000 limit: kept as is, noted as possible follow-ups. |
