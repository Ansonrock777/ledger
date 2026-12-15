# Observability basics

_Draft by Claude, to be rewritten by Anson._

Health tells you the app is up; metrics count what happens (transfers posted, replays, open breaks); logs say what went wrong. Counters only count committed work. Logs are JSON, one object per line, and every request carries an id, so all lines of one request can be found with one search.

- Where in this repo: `common/RequestIdFilter`, `/actuator/health`, `/actuator/metrics`, `transfers_posted`
- Proved by: MetricsTest, RequestIdTest
