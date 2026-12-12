# Image vs container

_Draft by Claude, to be rewritten by Anson._

An image is a read-only template (Postgres 18, our API); a container is one running instance of it with its own writable layer.

- Where in this repo: `postgres:18`, ledger-api/Dockerfile (PR #20)
- Proved by: review-stack, M9.2
