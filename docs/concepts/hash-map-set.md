# Hash map / set

_Draft by Claude, to be rewritten by Anson._

A hash map finds a key in about constant time. EXACT matching puts entries into a map keyed by (reference, amount), then looks each bank line up once. Idempotency must NOT live in a map: it would be empty after a restart.

- Where in this repo: `Reconciler.exact`
- Proved by: ExactMatchTest
