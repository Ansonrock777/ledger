# Testcontainers

_Draft by Claude, to be rewritten by Anson._

Tests start a real, throwaway Postgres in Docker, so SQL, triggers and locks are tested for real and the dev database is never touched.

- Where in this repo: `support/PostgresTestDatabase`
- Proved by: every integration test
