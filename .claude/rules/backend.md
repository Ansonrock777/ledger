---
paths:
  - "ledger-api/**"
---

# Backend rules (ledger-api)

- Money is BIGINT paise. Never `float`, `double` or `BigDecimal` in the money path. JSON field is integer `amountPaise`.
- Money path uses raw SQL via Spring `JdbcClient`. No JPA/Hibernate. Every lock and statement must be visible.
- SQL is parameterised only. Never build SQL by string concatenation.
- `reconciliation/engine/` is pure Java: no Spring, JDBC or Jackson imports. ArchUnit enforces it.
- Timestamps are `TIMESTAMPTZ` in UTC. Use `clock_timestamp()` after the lock is taken, not `now()`.
- Idempotency lives in the database (unique index), never in a Java map.
- Errors are RFC 9457 `ProblemDetail` with no stack trace, SQL or internal detail.
- Tests use Testcontainers Postgres only, never the Compose dev database. Create fresh accounts per test (TRUNCATE/DELETE are blocked by design).
- Never weaken, skip or delete a test to make it pass.
- Check current docs before using an API: Spring Boot 4, Spring Security 7, Jackson 3 (`tools.jackson`), Testcontainers 2 changed APIs.
