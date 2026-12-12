# Cached vs derived balance

_Draft by Claude, to be rewritten by Anson._

A derived balance is computed from the entries every time (always right, gets slower). A cached balance is stored and updated with each posting (fast, can drift if something is wrong). We cache it and run an integrity job that proves the cache still matches the entries.

- Where in this repo: `accounts.balance`, `BalanceIntegrityJob`
- Proved by: IntegrityTest, T7, ADR-0003
