# Idempotency keys and request hashing

_Draft by Claude, to be rewritten by Anson._

Every payment gets a ticket number. The same ticket is only paid once.

**Example:** User 1 taps "pay" twice because the internet is slow. User 2 is paid once.

- Where in this repo: `transfers_idempotency` index, `RequestHash`, `Idempotent-Replayed` header
- Proved by: T1, sameKeyWithADifferentRequestIs409
