# Multi-stage builds and non-root user

_Draft by Claude, to be rewritten by Anson._

The build stage has Maven and the JDK; the final image keeps only a JRE and the jar, running as an unprivileged user, so it is smaller and a compromised app can do less.

- Where in this repo: ledger-api/Dockerfile (PR #20)
- Proved by: M9.2
