# Compose network and service names

_Draft by Claude, to be rewritten by Anson._

Containers in one Compose project share a network where each service is reachable by its name; inside it the database is `postgres:5432`, not localhost.

- Where in this repo: api service in docker-compose.yml (PR #20)
- Proved by: M9.2
