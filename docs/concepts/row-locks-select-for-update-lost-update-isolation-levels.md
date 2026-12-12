# Row locks, SELECT ... FOR UPDATE, lost update, isolation levels

_Draft by Claude, to be rewritten by Anson._

Two transfers that read the same balance and both write a new one lose one update. `SELECT ... FOR UPDATE` locks the rows so the second waits and then reads the new balance. Under READ COMMITTED plus these locks, the money path is safe without SERIALIZABLE.

- Where in this repo: `TransferRepository.readAccounts`
- Proved by: T2, ADR-0001
