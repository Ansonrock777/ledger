# Benchmark (M9.1)

Real numbers from one laptop. Raw k6 summaries are in `results/`.

## Setup

| | |
|---|---|
| Machine | HP Victus 15 (15-fb0xxx), AMD Ryzen 5 5600H (6 cores / 12 threads), 15 GB RAM, Windows 11 |
| API | the packaged jar (Java 25, Spring Boot 4.2), started by `scripts/review-stack.ps1`, on the host |
| Database | Postgres 18 in Docker Desktop (WSL2), throwaway container on port 5434 |
| Load | k6 2.4.0 in Docker (`grafana/k6:2.4.0`), 50 virtual users, 60 s, no think time |
| Data | 20 customer accounts (10 asha, 10 ravi), each funded with ₹10 lakh before the run |

Everything runs on the same laptop, so the load generator, the API and the database compete for
the same 6 cores. Treat the numbers as a comparison between scenarios, not as server capacity.

## Scenarios

- **spread**: `POST /transfers` of ₹1 between random pairs of the 20 accounts. Each transfer locks
  two of 20 rows; two random transfers share an account about 19 % of the time (estimated, lock
  waits were not measured).
- **hot**: `POST /deposits` of ₹1 into a random account by staff. Every deposit also locks the single
  OUTSIDE account row, so all deposits queue behind one lock (BUILD-PROMPT 9.1 "hot account").
- **auth**: `GET /me` only: one HTTP Basic login and no ledger work. It shows what every request pays
  before any ledger code runs.

## Run it

```powershell
cd ledger-api; .\mvnw.cmd verify; cd ..
.\scripts\review-stack.ps1
docker run --rm -v "${PWD}/bench:/bench" -e SCENARIO=spread grafana/k6:2.4.0 run /bench/transfers.js
docker run --rm -v "${PWD}/bench:/bench" -e SCENARIO=hot    grafana/k6:2.4.0 run /bench/transfers.js
docker run --rm -v "${PWD}/bench:/bench" -e SCENARIO=auth   grafana/k6:2.4.0 run /bench/transfers.js
.\scripts\review-stack.ps1 -Down
```

## Results

Measured on 2026-12-12. `results/*.json` are the raw k6 summaries of the runs marked "kept".

| Scenario | Requests/s | Median | p95 | p99 | Failed |
|---|---|---|---|---|---|
| spread (`POST /transfers`) | **103.3** | 441 ms | **705 ms** | 851 ms | 0 of 6,539 |
| hot (`POST /deposits`), run 1 | 89.5 | 443 ms | 1,022 ms | 1,364 ms | 4 of 5,662 (0.07 %) |
| hot (`POST /deposits`), run 2 (kept) | **96.0** | 426 ms | **1,018 ms** | 1,418 ms | 0 of 6,075 |
| auth (`GET /me`, no ledger work) | 126.8 | 381 ms | 504 ms | 567 ms | 0 of 8,010 |

Hot run 1 had 4 responses that were not 201 and no error at all in the API log, so they never
reached the application (most likely a connection dropped between the k6 container and the host);
run 2, with logging of any non-201 response added to the script, had none.

## What the numbers say

- **The ceiling here is mostly the cost of a request, not the ledger.** `GET /me` does no ledger
  work and still tops out at about 127 requests/s. It pays HTTP, the security filters, JSON and
  an HTTP Basic login, whose BCrypt check (strength 10) costs tens of milliseconds of CPU on
  purpose; BCrypt is most likely the biggest part, but it was not measured on its own. Transfers reach 103/s, so the
  locks, the two entries, the balance updates and the zero-sum check add only about 20 % on top.
  At 50 users with no pause the requests queue for CPU, which is where most of the 400-700 ms
  latency comes from.
- **The hot account shows in the tail.** Deposits run at about the same rate as transfers (90-96/s
  vs 103/s), but their p95 is about 45 % higher (1,018 ms vs 705 ms) and their p99 is 1.7 times
  higher: every deposit waits for the single OUTSIDE row lock, so a slow one holds up all the
  others, while spread transfers wait only when their accounts overlap. Caveats: the two
  scenarios also differ by endpoint (staff deposits vs customer transfers), there was one spread
  run, and the hot rate varied between runs (89.5 and 96.0/s), so the rate gap is within noise;
  the tail gap is the clearer signal.
- **At 100x.** Logins first: a session token or a much cheaper credential check per request instead
  of BCrypt every time (BCrypt belongs at sign-in only). Then the hot row: several OUTSIDE shard
  accounts (deposit into a random shard, sum the shards for reporting), or not caching the OUTSIDE
  balance at all, both discussed in docs/design.md. Then a real server: the database, the API and
  the load generator here all share one laptop's 6 cores.
