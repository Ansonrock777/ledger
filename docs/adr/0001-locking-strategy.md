# ADR-0001: Pessimistic row locks (SELECT ... FOR UPDATE, sorted) for transfers
Status: accepted · Date: 2026-12-11 · Task: M3.3

## Context
A transfer reads two balances, checks there is enough money, then writes two new balances.
If two transfers touch the same account at the same time, both can read the same old balance
("read-then-write" race). Shown in M3.1: with no lock, 100 concurrent transfers from one account
collided on `entries_account_seq` (two transfers took the same entry number); without that unique
index the second balance write would have silently overwritten the first (a lost update).
Forces: correctness first (never overspend, never lose an update), then simplicity and
explainability, then throughput. Postgres default isolation is READ COMMITTED.

## Decision
Inside one READ COMMITTED transaction, lock both account rows with
`SELECT ... FROM accounts WHERE id IN (:a, :b) ORDER BY id FOR UPDATE` before checking funds.
A second transaction that wants either row waits until the first commits, then reads the new
balance. Locks are always taken smaller id first, so two transfers can never wait on each other
in a circle (M3.2: locking in argument order gave 75 `40P01 deadlock detected` errors in 120
mixed A->B / B->A / cycle transfers; sorted order gave 0).

READ COMMITTED is enough once the rows are locked: every value the decision depends on
(balance, entry_seq) is read under the lock, and the lock holds until commit.

## Alternatives rejected
- **Optimistic locking (a `version` column, `UPDATE ... WHERE version = :v`, retry on 0 rows):**
  no waiting, good when conflicts are rare. But hot accounts (OUTSIDE, a busy merchant) conflict
  constantly, so most requests would retry, sometimes many times; retry loops must also stay
  idempotent. More code, worse under exactly the load that matters.
- **SERIALIZABLE isolation + retry on `40001`:** the database finds the conflict for us, with no
  explicit locks. But any transaction may fail with a serialization error, so every money call
  needs a retry wrapper; the failure rate grows with contention; and "why did it retry?" is
  harder to explain than "it waited for the lock".
- **Application-level locks (Java `synchronized`, Redis):** do not survive a restart or a second
  app instance; the database already has correct, crash-safe locks.

## Consequences
- Throughput on one account is serial: transfers on the same row queue. Every deposit and
  withdrawal locks the single OUTSIDE row, so OUTSIDE is a hot spot (measured in M9.1; options:
  several OUTSIDE shard accounts, or not caching the OUTSIDE balance).
- Waiting is bounded by the shortest possible transaction: no network calls inside it.
- Deadlocks are prevented by design (one global lock order), not detected and retried.
- If contention becomes a measured problem, revisit with sharded hot accounts before changing
  the isolation model.
