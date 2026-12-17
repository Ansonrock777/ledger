# Observability basics

_Draft by Claude, to be rewritten by Anson._

The app tells us how it is feeling: is it awake, how much did it do, and what happened. Every request gets a name tag.

**Example:** User 1 says their payment failed. We search for its tag and see every line about it.

- Where in this repo: `common/RequestIdFilter`, `/actuator/health`, `/actuator/metrics`, `transfers_posted`
- Proved by: MetricsTest, RequestIdTest
