# ADR-0003: Cached balance on the account row, checked by an integrity job
Status: accepted · Date: 2026-12-12 · Tasks: M1.1, M4.5, M9.1

## Context
An account's balance is, by definition, the sum of its entries. Every transfer needs the sender's
balance to refuse an overdraft, and the UI and API show balances all the time. Entries only ever
grow (append-only), so summing them gets slower forever. Forces: correct overdraft checks under
concurrency, fast reads, and a way to prove the books are still right.

## Decision
Keep a cached `balance` (and `entry_seq`) on the `accounts` row, updated in the same transaction
that inserts the entries, while that row is locked (`SELECT ... FOR UPDATE`, ADR-0001). The entries
stay the truth: each one also records `balance_after`. A `BalanceIntegrityJob` (daily at 02:00
Kolkata, and `GET /admin/integrity` on demand) recomputes everything from the entries in one
REPEATABLE READ snapshot and reports any disagreement at ERROR level: cached balance vs sum of
entries, all entries summing to zero, `balance_after` vs the running sum, `created_at` never going
backwards per account, and entry numbers 1..n.

## Alternatives rejected
- **Derived only** (no cached balance; `SUM(amount)` whenever needed): always right by
  construction, but every transfer would sum the sender's whole history inside the locked
  transaction, so cost grows with account age; the overdraft check would still need a lock to stop
  two transfers spending the same money, so the lock does not go away.
- **Cached balance without a check**: fast, but a bug, a manual SQL fix or a bad migration could
  make the cache drift silently, and nothing would notice until a customer did.
- **Periodic snapshots + sum since the snapshot**: bounded cost without a mutable column, but more
  moving parts (snapshot table, snapshot job, two code paths) for no benefit at this size.

## Consequences
- A balance read is one row; the overdraft check reads the locked row (no sum).
- Every posting updates two account rows. For the single OUTSIDE account this makes a hot row:
  all deposits and withdrawals queue on it. Measured in M9.1: deposits ran at about the same rate
  as spread transfers (96 vs 103 per second) but with a 45 % worse p95 and 1.7 times worse p99.
  At larger scale: shard OUTSIDE into several accounts, or stop caching OUTSIDE's balance (it is the
  one account allowed to go negative, so it needs no overdraft check).
- Correctness is proven continuously rather than assumed: T7 shows random operations keep the
  books right; `IntegrityTest` shows the job catches each kind of damage (drifted balance, money
  created, wrong `balance_after`, time going backwards, a gap in entry numbers).
- The entry time is forced to never go backwards per account
  (`GREATEST(clock_timestamp(), previous created_at)`), so a server clock step cannot break the
  as-of balance queries or set off the integrity check (D-042).
