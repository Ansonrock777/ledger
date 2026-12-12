# Database transactions (all or nothing)

_Draft by Claude, to be rewritten by Anson._

A transaction groups statements so that either all of them take effect at COMMIT or none do. A posting's transfer row, two entries and two balance updates are one transaction, so a crash or an error in the middle leaves nothing behind.

- Where in this repo: `TransferService.post` (@Transactional)
- Proved by: CrashIT (T4), insufficient-funds tests
