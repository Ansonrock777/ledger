# Progress log

Newest entry at the top. One entry per session (template: docs/BUILD-PROMPT.md Appendix C).

## 2026-12-16 · Review UI design pass
Done: branch feat/review-ui-design. One comparison table on break and suggestion detail, count tally filter, tighter header, mobile layout, skip link (D-057).
Checks: lint, typecheck, build ok; Playwright 9 passed (6 unit + 3 e2e with axe) against a fresh review stack.
Decisions: D-057.
Half-done: none.
Next: Anson's open items.
Open questions for Anson: none new.

## 2026-12-15 · Audit against BUILD-PROMPT and the guide · PR #28
Done: every item checked against the code. Missing and now added: JSON logs + request id, lock and statement timeouts (503), amount limit, JSON body limit, NUL/control-character checks, CSV year check, typo inside the date window is only a suggestion, group match not confirmed when more than 20 candidates. New tests: races (one key with ten amounts, withdrawal/transfer/reversal, uploads, runs, decisions), retry after a crash before commit, hostile input, lock timeout, the guide's worked example, daily job, confirm/reject in the browser.
Red first: NUL in memo -> 500; upload race -> 500; CSV year -5000 -> 201; 200 KB JSON -> 201; typo on the same day -> confirmed; transfer behind a held lock -> waited for ever.
Checks: mvnw verify BUILD SUCCESS (surefire 207, failsafe 2, 0 failures); review-ui lint, typecheck, build ok; Playwright 9 passed (6 unit + 3 e2e) against a fresh review stack.
Decisions: D-055, D-056.
PR review (Anson said: review and merge): fixed a database stall at login answering 401 (now 503), pool timeouts with a nested cause answering 500 (now 503), a typo suggestion lost to a similar reference outside the date window, failed requests logged as 200, and a daily-job test that proved too little.
Half-done: none. The benchmark was not repeated after these changes.
Also: end-to-end job added to CI after Anson's yes (D-056); it passed on its first GitHub run.
Next: Anson's open items (concept notes, video, AI-off review).
Open questions for Anson: none new.

## 2026-12-15 · Anson's answers on the open items
Done: library picks accepted, ADR-0001 read, seed passwords set, repo public (D-054).
Open (Anson): concept-note rewrite, AI-off review, delete the empty C:\ledgertmp folder.

## 2026-12-14 · Session 10 · Review screens click-test and fixes · done (PR)
Done: branch fix/review-screen-bugs. Clicked through sign-in, breaks, break detail, suggestions, match detail; fixed ambiguous-group candidates, stale screen after 409, generic tab title, "By user 3", plus three small error-state gaps.
Checks: mvnw verify ok (186 + 2 tests), lint ok, typecheck ok, build ok, unit 6 passed, e2e 2 passed (throwaway stack).
Decisions: D-053.
Half-done: none.
Next: nothing planned.
Open questions for Anson: the end-to-end CI job proposal still waits for a yes.

## 2026-12-14 · Session 10 · Task M8.1 Frontend CI job · done (PR)
Done: branch chore/M8.1-frontend-ci. `frontend` job added to CI (lint, types, build, unit); M8.1 passes=true; proposal updated.
Checks: npm ci ok (0 vulnerabilities), lint ok, typecheck ok, build ok, unit tests 6 passed.
Decisions: D-052.
Half-done: none.
Next: click-test of the review screens.
Open questions for Anson: the end-to-end CI job in docs/proposals/ci-frontend.md is still waiting for a yes.

## 2026-12-12 · Session 9 · M9.2 merged
Done: Anson said yes; PR #20 (container image + Compose app profile) merged after main was merged into it (log-file conflicts only, both sides kept). README quickstart and concept notes now point at `docker compose --profile app up`; M9.2 passes=true.
Open questions for Anson: the remaining items in the M9.4 entry below.

## 2026-12-12 · Session 9 · Task M9.4 Demo and release prep · done (PR), passes=false (Anson's decisions)
Done: branch docs/M9.4-release-prep-v2 (v1, PR #22, was closed: its history had test passwords on curl command lines, which the secrets scan flags; the clean branch avoids a force push). docs/demo-script.md (six beats, commands, backing tests), docs/resume-bullets.md (measured numbers with sources). Secrets scan (gitleaks v8.30.1, full history): 60 commits, no leaks found.
Final checks: backend spotless:check ok, mvnw verify BUILD SUCCESS (surefire 185, failsafe 2, 0 failures); review-ui lint ok, typecheck ok, build ok, Playwright 8 passed (6 unit + 2 e2e with axe, dark and light) against a fresh review stack; gitleaks 60 commits no leaks. scripts/review-stack.ps1 now runs a copy of the jar (a running stack had locked target/*.jar and made verify fail at repackage).
Decisions: D-051.
Half-done: none of Claude's. Waiting for Anson: (1) merge PR #20 (container image, deployment config); (2) yes/no on the CI jobs in docs/proposals/ci-frontend.md; (3) confirm the UI library picks (M8.0); (4) read ADR-0001 (M3.3); (5) rewrite docs/concepts in your own words (M9.3); (6) decide when to make the repo public; (7) the 90-minute AI-off review session: explain and hand-trace two earlier concepts on paper (suggested: the deadlock in T3 and the edit-distance table), any time you like.
Next: project complete apart from the items above.

## 2026-12-12 · Session 9 · Task M9.3 Docs · done (PR), passes=false (Anson's rewrite)
Done: branch docs/M9.3-docs. README (quickstart, diagram, 8 tests, numbers, 100x, not building, did not build), docs/design.md (comparison with Square Books and Stripe Ledger from their published posts), docs/adr/0003-cached-balance-integrity-job.md, docs/concepts/ (37 drafts + index).
Checks: documentation only; commands and file paths in the README checked against the repo.
Decisions: D-050.
Half-done: concepts need Anson's own words (BUILD-PROMPT 2.1).
Next: M9.4 demo script, resume bullets, secrets scan, final checks.
Open questions for Anson: rewrite docs/concepts/*.md in your own words when studying.

## 2026-12-12 · Session 9 · Task M9.2 Application image · done (PR, not merged: needs Anson's yes)
Done: branch feat/M9.2-app-image. ledger-api/Dockerfile (Maven build stage, JRE run stage, non-root), .dockerignore, Compose `api` service in profile `app`.
Checks: built and started as an isolated Compose project with test-only values: health UP, staff sign-in via /me, uid 999 (ledger), image 373 MB; torn down with its own volume. Backend tests unchanged (no Java changes).
Decisions: D-049.
Learning: multi-stage builds, Compose networking, healthcheck order = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: PR waits for Anson (deployment config is on the ask-first list).
Next: M9.3 docs.
Open questions for Anson: say yes to merging the M9.2 PR (Dockerfile + Compose app profile).

## 2026-12-12 · Session 9 · Task M9.1 Benchmark · done (PR)
Done: branch feat/M9.1-benchmark. bench/transfers.js (k6: spread, hot, auth scenarios, 50 VUs, 60 s), bench/README.md (setup, method, results, analysis), raw summaries in bench/results/.
Results (HP Victus 15, Ryzen 5 5600H): spread 103.3 transfers/s p95 705 ms; hot 96.0 deposits/s p95 1,018 ms (run 1 89.5/s with 4 unexplained client-side non-201s); auth 126.8 req/s p95 504 ms.
Decisions: D-048.
Learning: hot account contention = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M9.2 application image (needs Anson's yes before merge: deployment config), M9.3 docs.
Open questions for Anson: none new.


## 2026-12-12 · Session 9 · Task M8.4 End-to-end and accessibility · done (PR)
Done: branch feat/M8.4-e2e-a11y. Playwright e2e (log in, open, explain, Esc) with axe on every page in dark and light; shortcuts switch, field token, titles, loading status, reduced motion, unsaved-note guard, unique link names, stronger highlight, one selected style, neutral toasts. scripts/review-stack.ps1 hardened (tolerant -Down). tests/e2e/README.md. CI e2e job added to the proposal.
Checks: lint ok, typecheck ok, build ok; Playwright 8 passed (6 unit + 2 e2e: dark and light) against a fresh review stack. PR #18 review: axe had only checked light (Playwright default); dark is now emulated. Suggestions grid reflows on narrow screens.
Decisions: D-047.
Learning: questions in docs/EXPLAIN-BACK.md.
Half-done: none. M8 complete apart from Anson's steps (M8.0 library picks, M8.1 CI job).
Next: M9.1 benchmark.
Open questions for Anson: (1) confirm UI library picks (M8.0); (2) yes/no on the CI jobs in docs/proposals/ci-frontend.md.

## 2026-12-11 · Session 8 · Tasks M8.2-M8.3 Review screens · done (PR)
Done: branch feat/M8.2-M8.3-review-screens. AppShell, BreaksList (filters, counts, date order, j/k/Enter, states), BreakDetailView (side by side, differences in words, explain form, e/Esc), Suggestions list + MatchDetailView (confirm/reject), query hooks with refetch after decisions, compare/format/keys helpers, themed toasts, plain rule names. scripts/review-stack.ps1 (throwaway stack with demo data), .claude/launch.json.
Checks: lint ok, typecheck ok, build ok, unit tests 6 passed. Manual run in the browser against review-stack data: list shows 8 open breaks with correct counts; j/k + Enter opens a break; amount mismatch highlighted; e + note + Save -> Explained + toast, list refetched (7 open / 1 explained); Esc back; light theme; suggestion opened and confirmed -> toast, empty state. No console errors.
Decisions: D-046.
Learning: questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M8.4 Playwright end-to-end + axe, design and accessibility reviews.
Open questions for Anson: none new.

## 2026-12-11 · Session 8 · Tasks M8.0-M8.1 UI decisions, scaffold and typed client · done (PR), passes=false (Anson's steps)
Done: branch feat/M8.0-M8.1-ui-scaffold. Backend: springdoc 3.2.1, CORS for the UI origin, OpenAPI security scheme, OpenApiSnapshotTest (snapshot + CORS), review records renamed BankLineView/BookEntryView (schema clash). review-ui: create-next-app 16.5.1, libraries from 8.2, design tokens + IBM Plex, providers (Query, themes, toasts, auth), typed openapi-fetch client with in-memory Basic credentials, formatPaise + unit tests, sign-in calling GET /me. docs/proposals/ci-frontend.md.
Checks: backend verify BUILD SUCCESS (surefire 185, failsafe 2, 0 failures); review-ui lint ok, typecheck ok, build ok, unit tests 2 passed.
Decisions: D-044, D-045.
Learning: questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M8.2-M8.3 breaks list, detail and actions.
Open questions for Anson: (1) confirm the UI library picks (M8.0; /pick-ui-library is not installed); (2) say yes to the CI frontend job in docs/proposals/ci-frontend.md (M8.1).

## 2026-12-11 · Session 8 · Task M7.3 Generator and T8 · done (PR)
Done: branch feat/M7.3-generator-t8. reconciliation/demo: ScenarioGenerator (seeded scenario + CSV + ground truth), ScenarioLoader (books via TransferService), DemoDataRunner (profile demo). DevUserSeedRunner ordered before it. T8ReconciliationTest (own database, exact ground truth), ScenarioGeneratorTest (determinism, engine = ground truth for 200 seeds), GeneratedStatementTest (CSV passes the strict parser; it caught unquoted commas). demo-data/ git-ignored.
Checks: spotless ok; verify BUILD SUCCESS locally, surefire Tests run: 183, failsafe 2, Failures: 0.
Decisions: D-043.
Learning: questions in docs/EXPLAIN-BACK.md.
Half-done: none. Milestones M5-M7 complete; backend feature work done.
Next: M8 break-review UI.
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Tasks M6.1-M7.2 (AMOUNT_DATE, edit distance, FUZZY_REF, subset sum, GROUP, breaks) · done (PR)
Done: branch feat/M6-M7-matching-breaks. engine: EditDistance (table + rolling), SubsetSum (backtracking, caps, up to 2), Reconciler full pipeline (EXACT, duplicates, AMOUNT_DATE two pointers, FUZZY_REF buckets, GROUP, leftovers) with History (rejected pairs, matched lines); Settings.lookaroundDays. Service: history, closing stale breaks. ReviewRepository + ReviewController (matches list/confirm/reject, breaks list/detail/explain, audit, breaks_open gauge). Entry created_at now never goes backwards per account (GREATEST with the previous entry).
Checks: spotless ok; verify BUILD SUCCESS locally, surefire Tests run: 179, failsafe 2, Failures: 0 (new: EditDistanceTest 2, SubsetSumTest 4, MatchingStepsTest 14, ReconcilerPropertyTest 2, ReviewApiTest 7, IntegrityTest +1). One earlier run had a one-off T7 integrity failure (OUTSIDE created_at stepped back); see D-042.
Decisions: D-041, D-042. M4.5 now passes (breaks_open exists).
Learning: two pointers, intervals, DP, backtracking, reconciliation + breaks, Big-O = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M7.3 generator and T8.
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Milestone M5 (M5.1 statement upload, M5.2 engine + EXACT) · done (PR)
Done: branch feat/M5-statements-exact. V8 reconciliation tables (runs, matches, match_entries, breaks) with one-way decision triggers and column grants. statement/StatementCsv (strict parser), StatementRepository, StatementController (POST/GET /statements, 1 MB, 409 on same file or known bank line ids). reconciliation/engine (BankLine, BookEntry, Match, Break, Result, Settings, Rule, BreakType, References, Reconciler with EXACT). ReconciliationRepository/Service/Controller (POST /reconciliations, advisory lock, audit). ApiProblem can carry an `errors` list. STAFF-only URLs for /statements, /reconciliations, /breaks, /matches. ImmutabilityTest: plain TRUNCATE of entries/statement_lines is now refused by the new foreign keys first, so the test checks both that and TRUNCATE ... CASCADE reaching the trigger.
Checks: spotless ok; verify BUILD SUCCESS locally, surefire Tests run: 148, failsafe 2, Failures: 0 (new: StatementCsvTest 5, StatementApiTest 6, ExactMatchTest 5, ReconciliationApiTest 2, ReconciliationSchemaTest 4).
Decisions: D-039, D-040.
Learning: hash map / set = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M6 (AMOUNT_DATE, edit distance, FUZZY_REF).
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Task M4.6 Crash test · done (PR)
Done: branch feat/M4.6-crash-test. transfer/CrashPoints (halt hooks, inert without fault-test profile + point), wired into TransferService.post. maven-failsafe-plugin (Boot-managed) runs *IT after package. CrashIT: real jar in its own process, both T4 variants. PostgresTestDatabase.newContainer() shared.
Checks: spotless ok; verify BUILD SUCCESS locally: surefire Tests run: 126, failsafe Tests run: 2, Failures: 0.
Decisions: D-038. Lesson added to CLAUDE.md (Windows 8.3 TEMP path breaks NIO selectors).
Learning: crash testing = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none. Milestone M4 complete (M4.5 passes=false only for the breaks_open gauge, M7.2).
Next: M5.1 statement upload.
Open questions for Anson: an empty folder C:\ledgertmp was created while diagnosing the TEMP issue; the safety check blocked removing it. Delete it by hand.

## 2026-12-11 · Session 8 · Task M4.5 Integrity job and T7 · done (PR), passes=false until M7.2
Done: branch feat/M4.5-integrity-t7. integrity/BalanceIntegrityJob (5 rules, REPEATABLE READ, daily 02:00 IST, ERROR log), GET /admin/integrity, @EnableScheduling. Counters transfers_posted{kind} (after commit) and idempotent_replays; /actuator/metrics STAFF only. Tests: IntegrityTest 5 (clean + one per kind of damage, rolled back), MetricsTest 1, RandomOperationsTest 2 (T7 sequential with model, T7 concurrent). SecurityTest: STAFF on /admin/integrity is now 200 (was the planned 404), metrics 401/403 for others.
Checks: spotless ok; verify BUILD SUCCESS locally, Tests run: 124, Failures: 0.
Decisions: D-037.
Learning: cached vs derived balance, observability basics = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: breaks_open gauge waits for the breaks table (M7.2).
Next: M4.6 crash test T4.
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Task M4.4 History and as-of balance · done (PR)
Done: branch feat/M4.4-history-as-of. GET /accounts/{id}/entries (keyset, cap 100), GET /accounts/{id}/balance?at= (instant or Kolkata date). account/AsOfBalance (linear, binary search, TreeMap). LedgerFixtures.transferAt (chosen created_at). docs/explain/as-of-balance.sql + .txt (EXPLAIN ANALYZE BUFFERS on 200,000 entries, rolled back; dev DB left empty).
Checks: spotless ok; verify BUILD SUCCESS locally, Tests run: 116, Failures: 0 (new: HistoryApiTest 7, AsOfBalanceTest 2).
Decisions: D-036.
Learning: as-of balance and B-tree, binary search, sorted maps = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M4.5 integrity job and T7.
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Task M4.3 Reversal · done (PR)
Done: branch feat/M4.3-reversal. POST /transfers/{id}/reverse (STAFF), TransferService.reverse (TRANSFER only, via post: locks, funds check, audit), 409 from the reverse-once index (also under a 10-way race), reversal request hash names the reversed transfer.
Checks: spotless ok; verify BUILD SUCCESS locally, Tests run: 107, Failures: 0 (new: ReversalTest 8, RequestHashTest +1). PR #9 review: same-key reversals racing could get 409 instead of a replay; fixed (reverse runs the posting in its own transaction, then looks the key up in a new one).
Decisions: D-035.
Learning: reversals vs edits = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M4.4 history and as-of balance.
Open questions for Anson: none.

## 2026-12-11 · Session 8 · Task M4.2 Deposits, withdrawals, audit log · done (PR)
Done: branch feat/M4.2-deposits-audit. V7 audit_log (append-only). audit/AuditLog (MANDATORY transaction, JSON detail). POST /deposits, POST /withdrawals (STAFF by URL, bankReference required) through TransferService.post; audit row for every non-TRANSFER posting, written before the funds check. AccountRepository.outsideId.
Checks: spotless ok; verify BUILD SUCCESS locally, Tests run: 98, Failures: 0 (new: DepositWithdrawalTest 9, ImmutabilityTest.auditLogIsAppendOnlyToo). Docker Desktop works again.
Decisions: D-034.
Learning: audit trail = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M4.3 reversal.
Open questions for Anson: none.

## 2026-12-11 · Session 7 · Task M4.1 Login and authorisation · done (PR)
Done: branch feat/M4.1-login-authorisation. spring-boot-starter-security (replaces spring-security-crypto) + security-test. security/LedgerUser (principal with db id), SecurityConfig (HTTP Basic, BCrypt via users table, stateless, CSRF off, /admin/** STAFF, health public), MeController (GET /me). Ownership: GET /accounts/{id} owner or STAFF; POST /transfers owner of the from-account only, initiated_by = logged-in user; POST /accounts USER for self, STAFF names a USER owner. Fixtures: newUser(role, name, password), as(userId), asOwnerOf, asStaff.
Checks: spotless:check + test-compile ok locally. Docker Desktop's engine would not start on this machine (UI up, `docker desktop status` = stopped, restart timed out), so the Testcontainers suite ran in CI only (see PR).
Decisions: D-033.
Learning: authentication vs authorisation, BOLA = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M4.2 deposits, withdrawals, audit log.
Open questions for Anson: Docker Desktop engine stuck in "stopped"; restart Docker Desktop before running tests locally.

## 2026-12-11 · Session 6 · Milestone M3 (M3.1 lost update, M3.2 deadlock, M3.3 ADR) · done (PR)
Done: branch feat/M3-locking-concurrency. support/Race (N platform threads released together by a CountDownLatch); LedgerFixtures.ownerOf + accountProblems (balance = sum of entries = last balance_after, seq 1..n, no negative USER entry). ConcurrencyTest: T2, T3, T1 concurrent. TransferRepository.readAccounts: ORDER BY id FOR UPDATE. ADR-0001.
Red runs (kept on purpose, README material):
- M3.1, no lock, T2: `DuplicateKeyException ... duplicate key value violates unique constraint "entries_account_seq" Detail: Key (account_id, seq)=(2, 15) already exists.` (and (2, 7), ...). Two transfers read the same entry_seq/balance; only the unique index stopped the lost update.
- M3.2, FOR UPDATE in argument order, T3 (120 transfers A->B, B->A, B->C, C->A): 75 x `PessimisticLockingFailureException: ERROR: deadlock detected` (`Process 90 waits for ... lock on tuple (0,94) ...; blocked by process 86`), 38 s.
Green: sorted locks -> ConcurrencyTest 3/3 in 8 s. Full verify: Tests run: 76, Failures: 0.
Decisions: D-032; ADR-0001.
Learning: row locks, deadlocks, concurrency testing = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: M3.3 passes=false only because "Anson has read the ADR" is his own step (D-019).
Next: M4.1 login and authorisation.
Open questions for Anson: none.

## 2026-12-11 · Session 5 · Milestone M2 (M2.1 transfer path, M2.2 idempotency) · done (PR)
Done: branch feat/M2-transfers-idempotency. common/ApiProblem + ApiExceptionHandler (ProblemDetail, generic 500, field errors map, safe JSON-parse messages); strict Jackson + no error internals in application.yml; spring-boot-starter-validation. account/AccountRepository + AccountController (POST/GET /accounts). transfer/Posting, RequestHash, TransferRepository (all SQL visible), TransferService (6.1 steps 2-11 with ON CONFLICT idempotency), TransferController (POST /transfers, Idempotency-Key, 201/200+Idempotent-Replayed). Accounts are read WITHOUT a row lock on purpose: M3.1 shows the lost update first.
Checks: spotless:check ok; verify BUILD SUCCESS, Tests run: 73, Failures: 0 (new: TransferApiTest 14 incl. T1_sameRequestTenTimesMovesMoneyOnce, RequestHashTest 3).
Decisions: D-030, D-031. Lesson added to CLAUDE.md: gh pr merge --delete-branch deletes the local branch too.
PR #5 review fixes: transfer from OUTSIDE is 422 (was a wrong 404); key checked before account lookup; 500 reply no longer promises "nothing was changed" (a COMMIT can fail after saving) and tells the client to retry with the same key; unexpected errors logged with method, path and Idempotency-Key; 422 no longer shows the balance; duplicate JSON keys rejected (strict-duplicate-detection); clearer messages on "should never happen" lookups. Two review points moved to M3 on purpose: concurrent same-key requests (T1 concurrent variant is M3.2) and the 500 a seq collision gives without row locks (M3.1).
Learning: transactions, idempotency = explained; questions in docs/EXPLAIN-BACK.md.
Half-done: none.
Next: M3.1 lost update, red then green.
Open questions for Anson: none.

## 2026-12-11 · Session 4 · Milestone M1 (M1.1 users/accounts, M1.2 immutability, M1.3 zero-sum) · done (PR)
Done: branch feat/M1-schema-zero-sum-immutability. V2 users + accounts (CHECK balance, single OUTSIDE partial unique index, owner/type check, column UPDATE grant, OUTSIDE row); V3 transfers + entries with constraints from 5.3 and append-only triggers (row + TRUNCATE); V4 deferred zero-sum constraint triggers on entries and transfers; V5 statements + statement_lines, append-only. UserSeeder/DevUserSeedRunner (BCrypt via spring-security-crypto). Test support: LedgerFixtures (posts consistent transfers), connectAsApp/connectAsOwner.
Checks: spotless:check ok; verify BUILD SUCCESS, Tests run: 43, Failures: 0 (new: AccountSchemaTest 8, PaiseNotDoubleTest 4, UserSeederTest 1, ImmutabilityTest 4 incl. T5, ZeroSumTest 5 incl. T6). Dev: jar on Compose DB applied V2-V4 as owner, health UP; demo users skipped (LEDGER_SEED_* not in .env yet).
Decisions: D-025 to D-028; ADR-0002 (BIGINT paise).
Learning: zero-sum, append-only, paise = explained; questions in docs/EXPLAIN-BACK.md.
PR #4 review fixes: V6 (entries only in the transfer's own transaction; red first, then green; flyway_schema_history INSERT revoked) (D-029); each zero-sum trigger proved alone (other trigger disabled inside a rolled-back tx); ConstraintGuardsTest (10: idempotency key, reverse once, reversal link, bank reference, zero amount, seq, one entry per account, file sha, bank line id, BIGINT money columns, flyway history); refusal tests now run in rolled-back transactions; TRUNCATE assertions name the table; fixture bug fixed (staff user created in its own committed transaction). verify: Tests run: 56, Failures: 0.
Half-done: none.
Next: M2.1 transfer path.
Open questions for Anson: add LEDGER_SEED_USER_PASSWORD and LEDGER_SEED_STAFF_PASSWORD to your .env (see .env.example) to get the demo logins.

## 2026-12-11 · Session 3 · Tasks M0.3 Flyway, Testcontainers, ArchUnit + M0.4 CI · done (PR #3)
Done: branch feat/M0.3-M0.4-flyway-testcontainers-ci. pom: starter-jdbc, starter-flyway + flyway-database-postgresql, postgresql driver, jdbc/flyway test starters, spring-boot-testcontainers, testcontainers-postgresql + junit-jupiter (TC 2.0.5), archunit-junit5 1.5.1. application.yml imports the repo .env; dev datasource = ledger_app, Flyway = owner; dev block off under profile test. V1__baseline. support/PostgresTestDatabase (owner via @ServiceConnection(type=FlywayConnectionDetails), ledger_app via JdbcConnectionDetails, same 01-roles.sh, tag read from docker-compose.yml), @IntegrationTest, test-classpath config forcing profile test. PropertyCheck + self-test. EnginePurityTest (+ impure fixture proving the rule fires). JVM in UTC. .github/workflows/ci.yml (backend + gitleaks).
Checks: spotless:check ok; verify BUILD SUCCESS, Tests run: 14, Failures: 0 (DatabaseSetupTest 6, HealthEndpointTest 1, PropertyCheckTest 5, EnginePurityTest 2). Dev: jar against Compose DB -> health 200 UP, Flyway "Successfully applied 1 migration", flyway_schema_history installed_by ledger_owner, ledger_app SELECT yes / UPDATE no. gitleaks v8.30.1 (Docker): history 7 commits + working tree, no leaks.
Problem seen: first Testcontainers run: `FATAL: invalid value for parameter "TimeZone": "Asia/Calcutta"` (Windows IST alias, not in the PG18 image's tzdata) -> JVM in UTC (D-021). Also found and closed a gap: a plain @SpringBootTest would have used the dev datasource; now every test context has profile test.
Decisions: D-020 to D-024; ADR-0004 (own property helper).
Learning: Testcontainers, randomised testing with seeds = explained; questions in docs/EXPLAIN-BACK.md.
PR #3 review (code, tests, comments) fixes: one shared test context and container (@AutoConfigureMockMvc moved into @IntegrationTest); default-privilege probe test (ledger_app gets only SELECT/INSERT on owner tables); TestProfileGuardTest (plain @SpringBootTest still has profile test, no dev datasource); /actuator/env|beans|configprops 404 test; PropertyCheck: -D props tested, distinct inputs tested, generator failures report their seed, PowerShell-safe quoting in the hint; ArchUnit fixtures for JDBC and Jackson, org.postgresql banned; gitleaks moved to secrets.yml (every push + weekly full history); comment fixes. verify: Tests run: 21, Failures: 0, one postgres:18 container. CI green on the first push (run 48723955551).
Half-done: none.
Next: M1.1 Users and accounts.
Open questions for Anson: none.

## 2026-12-11 · Session 2 · Task M0.2 Postgres in Docker · done (PR #2)
Done: branch feat/M0.2-postgres-docker. docker-compose.yml (postgres:18, named volume ledger-pgdata at /var/lib/postgresql, healthcheck pg_isready, port 5433, restart unless-stopped, log_statement=ddl, log_lock_waits=on, env from .env); db/init/01-roles.sh (ledger_app LOGIN, CONNECT + schema USAGE, default privileges SELECT/INSERT on owner's tables, no CREATE on public); scripts/db-up, db-down, db-reset (type "wipe"), db-psql (-As owner|app, connects via -h postgres so passwords are checked); README dev-database section.
Checks: db-up -> "Postgres is healthy on localhost:5433"; compose ps healthy (18.7); \du shows both roles; app login works, wrong password -> "password authentication failed"; as ledger_app on a scratch table: INSERT/SELECT ok, UPDATE/DELETE/TRUNCATE -> "permission denied for table", CREATE TABLE -> "permission denied for schema public"; down/up kept a marker row; compose config ok; spotless:check ok; verify BUILD SUCCESS (Tests run: 1, Failures: 0).
Problem seen: first run logged the ledger_app password in plain text (log_statement=ddl also applies during init). Fixed with SET log_statement='none' in the init script (D-018); verified on a throwaway stack; leaked log line gone after down/up. Anson's .env.local renamed to .env (D-017).
Decisions: D-016 to D-019.
Learning: 7 Docker concepts explained; explain-back questions written to docs/EXPLAIN-BACK.md (D-019: no chat quizzes).
PR #2 review (pr-review-toolkit: code, silent-failure, comments) fixes: healthcheck now pg_isready -h 127.0.0.1 (the socket-only init server no longer counts as healthy); db-up checks ledger_app exists and stops early on unhealthy/exited; scripts share scripts/_env.ps1 (quotes, comments, shell overrides, POSTGRES_DB default like Compose); no $ErrorActionPreference='Stop' around docker (stderr progress lines broke redirected runs); db-psql passes the password by env-var name (not on the command line), plain $args passthrough (-d/-v no longer eaten), ON_ERROR_STOP, exit-2 hint; db-reset cancel exits 1; init script also sets log_min_error_statement=panic; 01-roles.sh mode 100755. Re-tested on a throwaway stack: fresh init via db-up ok, no password in logs, -tA passthrough ok, failing SQL exits 1, PGPASSWORD cleared, reset cancel (exit 1, volume kept) and wipe (fresh init, healthy) ok. Real stack recreated with the new healthcheck, data kept.
Half-done: real `UPDATE entries` check waits for the entries table (M1.2, T5). tasks.json passes=false for M0.2 on purpose (see its notes).
Next: M0.3 Flyway, Testcontainers, ArchUnit.
Open questions for Anson: does .\mvnw.cmd spring-boot:run start in your terminal (D-015)?

## 2026-12-10 · Session 1 · Task M0.1 Backend skeleton and version pins · done (awaiting explain-back, commit, PR)
Done: branch feat/M0.1-backend-skeleton. Maven wrapper 3.3.4 (official only-script files, Maven 3.9.16 zip SHA-256 pinned), pom (Boot 4.2.0, Java 25, webmvc, actuator, webmvc-test, Spotless + palantir), LedgerApplication, application.yml (only health exposed), HealthEndpointTest, .env.example, README stub.
Checks: spotless:check BUILD SUCCESS; verify BUILD SUCCESS (Tests run: 1, Failures: 0); java -jar + GET /actuator/health -> HTTP 200 {"groups":["liveness","readiness"],"status":"UP"}.
Warnings (harmless, not fixed): Spotless sun.misc.Unsafe deprecation on Java 25; Mockito self-attaching notice (revisit when Mockito is used).
Problem seen: first java -jar run failed with SocketException "Invalid argument: connect" (JDK UnixDomainSockets under long Windows temp path); fixed with -Djdk.net.unixdomain.tmpdir=C:\Temp\jdk-uds. Possibly sandbox-only, see D-015.
Decisions: D-012 to D-015.
Learning: Maven wrapper, Boot parent/starters = explained (light concepts, no full explain-back).
Half-done: none.
Next: M0.2 Postgres in Docker.
Open questions for Anson: does .\mvnw.cmd spring-boot:run start cleanly in your own terminal?

## 2026-12-10 · Session 0 · Task S0 Bootstrap memory files · done (committed 8a3bce5, pushed to main)
Done: private GitHub repo Ansonrock777/ledger created; git init (branch main, remote origin, no commit); .gitignore, .gitattributes; docs/BUILD-PROMPT.md copied; .claude/rules/{backend,migrations,frontend}.md; docs/tasks.json seeded (36 tasks); docs/DECISIONS.md D-001 to D-011; LEARNING-LOG.md; empty docs/adr and docs/concepts; CLAUDE.md approved (with PR-only workflow); .claude/settings.json and scripts/hooks/block-applied-migration.ps1 approved and written.
Checks: no application code yet, so no build. tasks.json parses (36 tasks, all depends_on valid). Migration hook tested on a dummy file: untracked exit 0, tracked exit 2, non-migration exit 0; dummy removed.
Environment: Java 24.0.2 (needs JDK 25), Docker 28.0.4 installed but daemon not running, Node 22.14.0, npm 11.4.2, git 2.48.1, no global Maven (wrapper). Skills present: frontend-design, emil-design-eng, design-taste-frontend, context7-mcp, design:accessibility-review. Missing: pick-ui-library. context7 MCP needs /mcp sign-in.
Decisions: D-001 to D-011.
Learning: none yet.
Half-done: first commit not made (bootstrap commit goes straight to main per D-010; every later change via PR).
Next: M0.1 on a branch (feat/M0.1-backend-skeleton). Before M0.1: install JDK 25, start Docker Desktop.
Open questions for Anson: say "commit" (and "push" for the bootstrap commit to main).
