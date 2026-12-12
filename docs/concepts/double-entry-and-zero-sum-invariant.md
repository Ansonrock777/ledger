# Double-entry and zero-sum invariant

_Draft by Claude, to be rewritten by Anson._

Every movement of money is written twice: minus on the account it leaves, plus on the account it reaches. Because both halves are always written together, all entries of a transfer, and of the whole ledger, add up to exactly zero. If they do not, money was created or lost, which is a bug by definition.

- Where in this repo: `entries` table; deferred trigger in V4; `OUTSIDE` account
- Proved by: ZeroSumTest (T6), BalanceIntegrityJob rule 2, T7
