# Testcontainers

_Draft by Claude, to be rewritten by Anson._

Tests get their own throwaway database, so they never touch yours.

**Example:** A test pays fake money from user 1 to user 2 in a new database, which is deleted afterwards.

- Where in this repo: `support/PostgresTestDatabase`
- Proved by: every integration test
