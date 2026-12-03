# AI Decision Log

How I used an AI coding assistant (Claude Code) on this assessment: what I asked, what I kept, and where I corrected or overruled it.

## Workflow

1. **Analyze before coding.** The AI found the ambiguities and proposed a design. No code was written yet.
2. **Write the spec down.** README, SPEC, AGENTS and CLAUDE.md came before any code. This gave the AI fixed rules to follow, and gave me something to check its output against.
3. **Decide explicitly.** The open questions became numbered decisions (D-1 to D-9) with trade-offs, so they were not settled silently in code.
4. **Implement in small, committed steps.** I ran `./mvnw test` after each change.
5. **Verify outside the tests.** Before I accepted the working version, I smoke-tested it with curl against the running app, including a restart to check persistence.
6. **Review for what can be removed.**

## Log

| Step | What I asked | Accepted | Changed | Rejected & why |
|---|---|---|---|---|
| 0 | Analyze the assignment and my assumptions; propose architecture, API, events, transaction boundaries and a 90-minute plan. No code. | Transactional outbox with a polling publisher; the three endpoints; the event envelope | – | Writing code at this stage. I wanted the design reviewed first. |
| 0b | Write README, SPEC, AGENTS, CLAUDE.md and this log. Separate employer requirements from my assumptions, and claim nothing as implemented. | The document structure; nine open decisions (OD-1 to OD-9) | – | – |
| 1 | Settle the open decisions | All nine recommended options (D-1 to D-9 in SPEC.md § 10) | – | The alternatives listed for each one. The trade-offs are recorded in SPEC.md § 10. |
| 2 | Scaffold a Spring Boot 3 / Java 21 project with Web, JPA, H2, Validation and Test | Skeleton, Maven wrapper, H2 file config | Only JDK 17 was installed, so I chose to install JDK 21 rather than downgrade. The AI generated the Maven wrapper, because Maven was not installed. | Kafka, RabbitMQ, Redis, Lombok: I excluded these up front as unnecessary for the scope. |
| 3 | Implement the persistence model (`Cart`, `CartItem`, `OutboxEvent`) | Outbox table: sequential `id` for ordering, UUID `eventId`, `published_at` as the published flag | **AI error caught:** it claimed Spring Boot defaults file-mode H2 to `create-drop`. When the H2 login failed, the cause turned out to be different: the default is `none`, with no default user. Now `ddl-auto=update` and `username=sa` are set explicitly. | – |
| 4 | Stop designing, get a working app: REST API, outbox + `@Scheduled` publisher, exactly three tests, README | Outbox publisher, logging `EventPublisher`, three `CartApiTest` cases | **I cut the scope.** The two-entity model was more than the requirements needed. I replaced `Cart` + `CartItem` with one `CartItem` keyed by `(cartId, productId)`, and dropped Flyway. As a result, the lock is per line (D-5) and the event `version` was dropped (D-6). | More tests and optional features: moved to README "Future improvements" to stay within the time budget. |
| 5 | Review code, config and docs for anything unnecessary | Removed an unused getter, a redundant overflow check, a test-only repository query and a redundant test setting. Fixed stale SPEC references. | – | Narrowing the `409` handler and de-duplicating the 1000 limit. Both are low value at this size; noted as follow-ups. |
| 6 | Is this complete? | The assessment: requirements met. Gaps: no remote yet, thin verification of my own assumptions, and this log missing steps 0 and 0b | – | – |
| 7 | Add tests for my own assumptions | Three tests: re-add keeps the price, invalid quantity returns `400` and changes nothing, removing a missing product returns `404` | I relaxed my earlier "exactly three tests" rule, because these behaviors were only checked by hand. | A `409` concurrency test: it needs threads or a race setup and costs more time than it is worth here. It stays listed as unverified. |

## Where I corrected or overruled the AI

- **Process.** Design came before code. I explicitly held back code generation until the decisions were written down.
- **Scope.** Detailed modeling was taking too long. I stopped the design work and simplified the model to one entity (step 4).
- **Dependencies.** Brokers, caches, Lombok and Flyway were excluded. The constraint was mine, not the AI's.
- **Facts.** The AI's claim about H2 defaults was wrong. It was caught by a failing login, not trusted (step 3).
- **Honesty.** SPEC.md § 9 separates automated tests, manual curl checks and unverified behavior (`409`, publisher failure). The AI is not allowed to call something "tested" unless it ran.

## How AI output was verified

- `./mvnw test` after every change (6 tests; see SPEC.md § 9).
- Manual curl run against `./mvnw spring-boot:run`:
  - every endpoint and error status
  - price kept on re-add
  - events logged in order
  - data still present after a restart
- I made each scope and design decision myself (steps 1, 4 and 5). The AI proposed options; it did not choose.
