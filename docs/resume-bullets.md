# Resume bullets

Every number below was measured in this repository (sources in brackets). Leave out any number you
cannot reproduce.

- Built an immutable double-entry ledger (Java 25, Spring Boot 4, Postgres 18) with idempotent posting
  and a zero-sum database constraint; verified with about 190 automated tests, including seeded
  property-based tests (500 random cases per property by default) and 100-way concurrent transfer
  tests with zero balance drift. [mvnw verify: 185 tests + 2 crash tests; PropertyCheck.DEFAULT_TRIES;
  ConcurrencyTest T2; BalanceIntegrityJob after RandomOperationsTest T7]
- Proved crash safety by halting the real application process mid-transfer: no partial transfer
  survives, and a retry after a crash returns the original result. [CrashIT, T4]
- Built a reconciliation engine that, on a 24-line synthetic bank statement, matched 19 lines
  automatically (exact, amount-and-date, one-to-many), suggested 1 likely typo for review and found
  all 5 seeded problems with no wrong matches, plus an audited review UI (Next.js 16, keyboard-driven, WCAG 2.2 AA checked with axe).
  [T8ReconciliationTest; review-stack run: matched 19, suggested 1, breaks 8; review-ui e2e]
- Benchmarked posting at 103 transfers/s (p95 705 ms) with k6 on a Ryzen 5 5600H laptop, measured
  hot-account contention (p95 +45 % when every request locks one row) and wrote a design doc comparing
  the approach with Square Books and Stripe Ledger. [bench/README.md, docs/design.md]
