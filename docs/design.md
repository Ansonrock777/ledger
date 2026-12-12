# Design: a ledger that cannot quietly be wrong

This is a learning project: a single-currency (INR) double-entry ledger with bank-statement
reconciliation. It is small, but every guarantee is enforced in the database, where application code
cannot bypass it, and proved by a test. This page explains the shape, the trade-offs, and how it compares with two
production ledgers that have published their designs.

## The shape

```
 client ──HTTP Basic──▶ Spring Boot API ──JdbcClient (raw SQL)──▶ Postgres 18
 (review UI,              │  TransferService: one transaction per posting
  curl, k6)               │  ReconciliationService ──▶ pure Java engine
                          ▼
                 audit_log, metrics, integrity job
```

- **Money moves as postings.** A transfer, deposit, withdrawal or reversal is one row in
  `transfers` and exactly two rows in `entries` (minus on one account, plus on the other). Money
  enters and leaves through one special `OUTSIDE` account, so the whole ledger always sums to zero.
- **The database is the last line of defence.** Amounts are `BIGINT` paise (ADR-0002). Triggers
  refuse any `UPDATE`, `DELETE` or `TRUNCATE` of history, even from a superuser, and the app's
  database role has no such rights anyway. A deferred constraint trigger checks at `COMMIT` that a
  transfer's entries sum to zero and that there are at least two. A `CHECK` stops customer balances
  going negative. A unique index makes a transfer reversible only once.
- **Each posting is one transaction.** Insert the transfer row (`INSERT ... ON CONFLICT DO NOTHING`
  on the idempotency key), lock both account rows in id order (`FOR UPDATE`, ADR-0001), check
  funds, insert the entries, update the cached balances, commit. A crash before the commit leaves
  nothing; a crash after it is answered by retrying with the same key (proved by killing the real
  jar mid-transfer, T4).
- **Balances are cached and checked.** The account row holds the balance; the entries are the
  truth; an integrity job recomputes everything from the entries (ADR-0003).
- **Reconciliation is a pure function.** Unmatched bank lines and unmatched OUTSIDE entries go into
  a deterministic engine (no Spring, no JDBC; ArchUnit enforces it): exact match by hash map, then
  amount and date by sort and two pointers, then likely typos by edit distance inside amount
  buckets (suggestions only, a person confirms), then one-to-many by bounded subset sum, then
  breaks. Wherever more than one answer fits, it does not guess.

## Trade-offs we accept

- **Pessimistic locks and a hot row.** Every deposit and withdrawal locks the OUTSIDE row. The
  benchmark (bench/README.md) shows it in the tail: about the same rate as spread transfers, but a
  45 % worse p95 and 1.7 times worse p99. Fine at this size; the fixes are known (below).
- **HTTP Basic on every request.** Simple and stateless, but every call pays a BCrypt check; on this
  laptop the login-only baseline tops out around 127 requests per second, close to the transfer
  rate (103/s). A real system would check the password once and then use a short-lived token.
- **Raw SQL instead of an ORM.** More code, but every lock and statement on the money path is
  visible and reviewable.
- **One currency, one database, no sharding.** Deliberately out of scope.

## Compared with Square Books and Stripe Ledger

**Square Books** ("Books, an immutable double-entry accounting database service", 2019) keeps
`books`, `journal_entries` and `book_entries`. Journal and book entries are append-only, mistakes are
fixed with correcting entries, and every journal entry must balance to zero. Each book carries its
current balance, the one mutable table, much like our `accounts` row, and book entries carry a
per-book version, like our `entries.seq` (with `accounts.entry_seq` as the counter). Differences: Books runs on Google Cloud Spanner and uses
UUIDs to avoid write hotspots, where we use one Postgres and sequential ids (our OUTSIDE row is
exactly the kind of hotspot Spanner designs avoid); the post does not describe idempotency or
concurrency control, which are central here (idempotency keys, sorted row locks, the T1-T3 tests).

**Stripe Ledger** ("Ledger: Stripe's system for tracking and validating money movement", stripe.dev,
2024) is an immutable log of events moving balances between typed accounts. It is Stripe's system of
record, and also used to *validate* money movement across many producer systems: its data quality platform checks that
clearing accounts return to zero ("clearing"), that events arrive on time and that nothing is
missing, at about 5 billion events a day. Our reconciliation is a small version of the same idea:
the bank statement is the outside system, and breaks are the "not cleared" items, each needing a
human explanation. Differences: Stripe validates flows reported by other systems after the fact,
at huge scale and with statistical checks; we own the postings ourselves and can refuse bad ones up
front with database constraints.

**Where we are stricter**: database-level guards a superuser cannot bypass by accident, a deferred
zero-sum check at commit, idempotency in the database, and crash tests against the real process.
**Where they are far ahead**: horizontal scale, multi-currency, many producers, and statistical
completeness checks.

## What we would change at 100x

1. **Authentication**: verify the password once (BCrypt), then a short-lived token per request.
2. **The hot OUTSIDE row**: several OUTSIDE shard accounts chosen at random per posting, or stop
   caching OUTSIDE's balance (it never needs an overdraft check, so nothing needs its row locked).
3. **Reads off the primary**: history and as-of balances from a read replica.
4. **Partitioning**: entries partitioned by time, with archived partitions checked once and frozen.
5. **Reconciliation at scale**: per-statement batches in a job queue instead of one advisory lock.
