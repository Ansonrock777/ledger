# Healthcheck and startup order

_Draft by Claude, to be rewritten by Anson._

A healthcheck tells Docker when a service is really ready; depends_on with condition service_healthy makes the API wait for the database.

- Where in this repo: docker-compose.yml
- Proved by: M9.2 app profile (PR #20)
