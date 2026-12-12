# Idempotency keys and request hashing

_Draft by Claude, to be rewritten by Anson._

A client sends a unique key with each money-moving request. The database stores it under a unique index, so a retry of the same request returns the first result instead of moving money again. A SHA-256 of the request's meaning detects a key reused for a different request (409).

- Where in this repo: `transfers_idempotency` index, `RequestHash`, `Idempotent-Replayed` header
- Proved by: T1, sameKeyWithADifferentRequestIs409
