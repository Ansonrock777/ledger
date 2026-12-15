# Ledger

A double-entry ledger with bank-statement reconciliation, built to learn how money systems stay
correct: no money lost, none created, none counted twice, even under retries, concurrency and
crashes. Java 25 + Spring Boot 4.2 + Postgres 18, with a Next.js 16 page for reviewing breaks.
**Learning project. Not for real money.**

Asha sends Ravi ₹500 (50,000 paise): Asha −50000, Ravi +50000, total 0. Always.

## Quickstart (three commands)

Needs JDK 25, Docker Desktop and Node 22. Copy `.env.example` to `.env` and set your own passwords
first (the demo logins come from `LEDGER_SEED_USER_PASSWORD` and `LEDGER_SEED_STAFF_PASSWORD`).
Run the API and the UI in two terminals (the API keeps running in its terminal).

```powershell
.\scripts\db-up.ps1                                                        # Postgres 18 in Docker
cd ledger-api; .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"  # API on :8080, demo data
cd review-ui; npm install; npm run dev        # second terminal, from the repo root: review page on :3000
```

The `demo` profile books a generated scenario and writes its bank statement to
`ledger-api/demo-data/seed-20261211/statement.csv`. Upload it (Swagger UI at
http://localhost:8080/swagger-ui.html, `POST /statements`), run `POST /reconciliations`, then sign in
to http://localhost:3000 as `staff` and work through the breaks. A throwaway stack with fixed test
passwords that books, uploads and reconciles in one go: build the jar first
(`cd ledger-api; .\mvnw.cmd verify`), then `.\scripts\review-stack.ps1`, then `npm run dev` in `review-ui`
(see `review-ui/tests/e2e/README.md`).
Or run the API in a container next to Postgres (same `.env`):
`docker compose --profile app up --build` (API on :8080, or `API_PORT` from `.env`); plain
`docker compose up` still starts only the database.

## How it fits together

```
 review UI (Next.js) ─┐
 Swagger / curl / k6 ─┼─ HTTP Basic ─▶ Spring Boot API ── raw SQL (JdbcClient) ──▶ Postgres 18
                      │                 │ TransferService: one transaction per posting
                      │                 │ ReconciliationService ─▶ pure Java matching engine
                      │                 └ audit log · metrics · daily integrity check
```

- Every movement is one `transfers` row and two `entries` (minus and plus). Money enters and leaves
  through one `OUTSIDE` account, so all entries always sum to zero.
- The database enforces the rules even if the Java code is wrong: amounts are `BIGINT` paise,
  history cannot be updated or deleted (triggers, plus an app role without those rights), a deferred
  trigger checks every transfer sums to zero at commit, customer balances cannot go negative, a
  transfer can be reversed only once, an idempotency key is used only once.
- Postings lock both account rows in id order (`SELECT ... FOR UPDATE`): no lost updates, no deadlocks.
- Nothing waits for ever: a statement stops after 5 s behind a lock or 30 s of work; the caller gets
  a 503, nothing is saved, and the same key can be retried.
- Logs are JSON, one object per line; every request has an id (`X-Request-Id` reply header,
  `requestId` in the logs), so one failed transfer can be followed through them.
- Balances are cached on the account row and proved against the entries by an integrity job.
- Reconciliation matches the bank statement against the OUTSIDE entries: exact (hash map), amount
  and date (sort + two pointers), likely typos (edit distance, suggestions only), one bank line paid
  by several entries (bounded subset sum), then breaks. Where two answers fit, it does not guess.

More: [docs/design.md](docs/design.md) (design and comparison with Square Books and Stripe Ledger),
[docs/adr/](docs/adr/) (locking, paise, cached balance, property-test helper),
[docs/DECISIONS.md](docs/DECISIONS.md), [docs/concepts/](docs/concepts/).

### Why a reversal can fail

A reversal sends the money back from the receiver. If Ravi already spent it, the reversal is refused
(422) rather than pushing Ravi's balance below zero: a negative customer balance would be money the
bank lent without anyone deciding to, and the database `CHECK` forbids it. Staff resolve such cases
another way (for example a later deposit). Only transfers can be reversed, once.

## The 8 acceptance tests

All run against real Postgres in Testcontainers (`cd ledger-api; .\mvnw.cmd verify`, Docker running).

| Test | Proves | Where |
|---|---|---|
| T1 | The same request 10 times (one after another, and all at once) moves money once | `TransferApiTest`, `ConcurrencyTest` |
| T2 | 100 concurrent transfers from an account with money for 50: exactly 50 succeed, never negative | `ConcurrencyTest` |
| T3 | Many A→B, B→A and A→B→C→A transfers at once: no deadlock | `ConcurrencyTest` |
| T4 | Killing the real jar mid-transfer leaves no half transfer; a retry after a crash returns the original | `CrashIT` (failsafe) |
| T5 | Editing or deleting history by hand is refused, even for a superuser | `ImmutabilityTest` |
| T6 | Entries that do not sum to zero, or a transfer with one entry, cannot commit | `ZeroSumTest` |
| T7 | After many random operations (and a concurrent run) the books still balance | `RandomOperationsTest` |
| T8 | A statement with 5 planted problems: all found, no wrong matches | `T8ReconciliationTest` |

Plus security tests (401/403, someone else's account, SQL-looking input stored as text, no internal
detail in errors, no passwords in logs), as-of balance and paging tests, property tests for edit
distance, subset sum and the matcher, and a Playwright test with an axe accessibility check
(`review-ui`, `npx playwright test`). About 210 backend tests in total. Races
beyond T1-T3 are covered too: one key with ten amounts, a withdrawal against a reversal, the same file
uploaded eight times, parallel reconciliation runs, confirm against reject.

## Numbers

From [bench/README.md](bench/README.md), k6, 50 virtual users, 60 s, everything on one laptop
(HP Victus 15, Ryzen 5 5600H, 15 GB):

| Scenario | Requests/s | p95 |
|---|---|---|
| Customer transfers spread over 20 accounts | 103 | 705 ms |
| Staff deposits, all through the one OUTSIDE row | 96 | 1,018 ms |
| Login only (`GET /me`), no ledger work | 127 | 504 ms |

The hot OUTSIDE row shows in the tail (p95 +45 %, p99 ×1.7), and the per-request cost, most likely
the BCrypt check of HTTP Basic, caps everything near 127 requests/s on this machine.

As-of balance query plan on 200,000 entries ([docs/explain/as-of-balance.txt](docs/explain/as-of-balance.txt)):
`Index Scan Backward using entries_account_created_idx`, 2 rows read, 0.1 ms. In plain words: the
index jumps straight to the last entry before the moment asked for, instead of reading the history.

## What I would change at 100x

Check the password once and use short-lived tokens; split the OUTSIDE account into shards (or stop
caching its balance); serve history from a read replica; partition entries by time; run
reconciliation as queued per-statement jobs. Details in [docs/design.md](docs/design.md).

## Not building

Real banks or real money, sign-up screens, many currencies, interest, loans, fraud detection,
microservices, Kafka, Redis, a screen for sending money (Swagger is enough), pending/held transfers.

## What I did not build (honesty section)

- **Many bank lines to one entry.** Grouping works one way only (one bank line, several entries).
  Next to add.
- **Throughput beyond one laptop.** The numbers above are from one machine running everything;
  no tuning was done to inflate them.
- **Statement formats.** One CSV format only, no bank-specific parsers.
- **Undoing decisions.** A confirmed match or an explained break cannot be reopened (by design:
  history is append-only), so a mistaken decision needs a follow-up note, not an edit.
- **Rejected suggestions** free their line and entry, which then show up as breaks on the next run;
  there is no "suggest something else" step.

## Layout

- `ledger-api/` Spring Boot API (Maven wrapper) · `review-ui/` Next.js review page ·
  `bench/` k6 benchmark · `scripts/` PowerShell helpers · `db/init/` database roles ·
  `docs/` build spec, tasks, decisions, ADRs, design, concepts

## Dev database (Postgres in Docker)

Postgres listens on `localhost:5433`. Two roles: `ledger_owner` runs migrations and owns the tables;
`ledger_app` is what the API uses: SELECT and INSERT on the app tables, UPDATE only on the cached
balance and entry counter (`accounts`) and on the review-decision columns (`matches`,
`match_entries.released`, `breaks`), never DELETE or TRUNCATE. `db/init/` runs only on the first start with an empty
volume. Helpers: `scripts/db-up.ps1`, `db-down.ps1`, `db-psql.ps1 [-As app]`, `db-reset.ps1`
(wipes data, asks you to type `wipe`).
