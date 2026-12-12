# Same image tag in dev, tests and CI

_Draft by Claude, to be rewritten by Anson._

Testcontainers reads the Postgres tag from docker-compose.yml, so dev, tests and CI cannot drift onto different versions.

- Where in this repo: `PostgresTestDatabase.composeImage`
- Proved by: DatabaseSetupTest
