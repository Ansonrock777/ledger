# Decision log

One entry per decision or judgment call (BUILD-PROMPT section 2.5). Newest at the bottom. Big ones also get an ADR in `docs/adr/`.

## D-001 (2026-12-10, task S0) Build tool: Maven with wrapper
Decision: Maven, using the Maven wrapper (`./mvnw`); no global Maven install needed.
Why: Anson knows Maven from Spring Boot work; the wrapper pins the Maven version per repo.
Rejected: Gradle.  ADR: none.  Decided by: Anson (default).

## D-002 (2026-12-10, task S0) Java 25 (LTS)
Decision: target Java 25. Machine had Java 24.0.2 at S0 (non-LTS, out of support); Anson installs a JDK 25 before M0.1.
Why: current LTS, first-class in Spring Boot 4. All project concepts work the same on 21.
Rejected: Java 21 (older LTS), Java 24 (non-LTS).  ADR: none.  Decided by: Anson (default).

## D-003 (2026-12-10, task S0) Login: HTTP Basic with seeded users
Decision: HTTP Basic, BCrypt hashes, users seeded (dev profile, passwords from environment). No sign-up.
Why: smallest secure option within the 4-hour login budget.
Rejected: JWT, because the learning value is in the ledger, not in token handling.  ADR: to write at M4.1.  Decided by: Anson (default).

## D-004 (2026-12-10, task S0) Base package and Maven group
Decision: `io.github.ansonrock777.ledger`.
Why: matches the GitHub account Ansonrock777; reverse-domain convention.
Rejected: none.  ADR: none.  Decided by: Anson (default).

## D-005 (2026-12-10, task S0) One monorepo, private until M9
Decision: one repo with `ledger-api/` and `review-ui/`. Created as private GitHub repo `Ansonrock777/ledger`; made public at M9 only after a secrets scan and Anson's yes.
Why: one CI file, one history, API and UI change together.
Rejected: separate repos per app.  ADR: none.  Decided by: Anson (default); repo created at Anson's request in S0.

## D-006 (2026-12-10, task S0) Rupees only (paise), timezone Asia/Kolkata
Decision: single currency INR stored as BIGINT paise; business timezone `Asia/Kolkata` (used for "end of day" in as-of queries). Storage timestamps are UTC.
Why: many currencies add work and little learning.
Rejected: multi-currency.  ADR: BIGINT paise vs NUMERIC ADR to write at M1.1.  Decided by: Anson (default).

## D-007 (2026-12-10, task S0) Original prompt file kept out of git
Decision: `Project A build prompt.md` in the repo root is gitignored; the tracked copy is `docs/BUILD-PROMPT.md`.
Why: avoid two copies of the source of truth drifting. Not deleted (deleting needs Anson's yes).
Rejected: committing both.  ADR: none.  Decided by: Claude (gap fill).

## D-008 (2026-12-10, task S0) Git default branch `main`, remote `origin`
Decision: `git init -b main`; `origin` = https://github.com/Ansonrock777/ledger.git. Nothing pushed yet.
Why: GitHub default; CI will trigger on `main`.
Rejected: `master`.  ADR: none.  Decided by: Claude (gap fill).

## D-009 (2026-12-10, task S0) `pick-ui-library` skill not installed
Decision: at M8.0 use the BUILD-PROMPT section 8.2 fallback picks unless Anson installs the skill before then.
Why: the skill was missing in the S0 environment check.
Rejected: none.  ADR: none.  Decided by: Claude (per BUILD-PROMPT 8.2).

## D-010 (2026-12-10, task S0) Every change reaches main through a PR reviewed with Anson
Decision: no direct pushes to `main`. One branch and one PR per task; Claude walks Anson through the diff and checks; Anson merges. Only exception: the S0 bootstrap commit goes straight to `main`, because an empty repo has no base branch for a PR.
Why: Anson's instruction; matches the learning goal (he reviews every change) and gives a clean history.
Rejected: committing straight to main (BUILD-PROMPT 2.3 step 13 implied it).  ADR: none.  Decided by: Anson.

## D-011 (2026-12-10, task S0) .claude/settings.json contents
Decision: deny Read/Edit of `.env`, `.env.local`, `.env.*.local`, `.env.development`, `.env.production`, `.env.test` (any folder); ask for `git commit`, `git push`, `gh pr merge`, `docker compose down -v` (Bash tool); PreToolUse hook on Edit|Write runs `scripts/hooks/block-applied-migration.ps1`.
Why: deny rules override allow rules, so a blanket `.env.*` deny could not exempt `.env.example`; listing the real variants keeps `.env.example` editable. Hook tested in S0: untracked file exit 0, tracked migration exit 2, other file exit 0.
Rejected: blanket `.env.*` deny; a Stop hook running the full test suite (too slow).  ADR: none.  Decided by: Claude, approved by Anson.

## D-012 (2026-12-10, task M0.1) Version pins
Decision: JDK Temurin 25.0.5.1 LTS; Spring Boot 4.2.0 (parent manages Spring 7, JUnit, Testcontainers, Flyway, Jackson 3); Maven 3.9.16 via wrapper 3.3.4 (only-script, SHA-256 pinned in maven-wrapper.properties); Spotless Maven plugin 3.12.0 with palantir-java-format 2.103.0; springdoc-openapi 3.2.1 and ArchUnit 1.5.1 (added when used).
Why: latest GA per repo1.maven.org maven-metadata.xml on 2026-12-10 (the search.maven.org index was stale). Maven 4.0 skipped: still release candidate.
Rejected: Boot 4.1.x (4.2.0 is GA); Maven 4.0.0-rc-7.  ADR: none.  Decided by: Claude, approved by Anson.

## D-013 (2026-12-10, task M0.1) One Maven project inside ledger-api/, no root pom
Decision: `ledger-api/` is a standalone Maven project with its own wrapper. Commands run from `ledger-api/` (`.\mvnw.cmd verify`). Overrides BUILD-PROMPT Appendix A's `./mvnw -pl ledger-api` example.
Why: only one Java module exists; a parent pom adds config with no gain. `review-ui/` uses npm, not Maven.
Rejected: root aggregator pom.  ADR: none.  Decided by: Claude, approved by Anson.

## D-014 (2026-12-10, task M0.1) DB and security starters deferred to M0.2/M0.3/M4.1
Decision: M0.1 pom has only webmvc, actuator and webmvc-test. JDBC, Flyway, Postgres driver arrive in M0.2/M0.3; Spring Security in M4.1.
Why: with no database running, the JDBC starter fails startup; adding it later avoids a temporary "exclude DB from health" workaround.
Rejected: add all starters now and exclude DB health.  ADR: none.  Decided by: Claude, approved by Anson.

## D-015 (2026-12-10, task M0.1) Tomcat start failure from Windows temp path: noted, not worked around
Decision: no code change. In Claude's session `java -jar` failed with `java.net.SocketException: Invalid argument: connect` (UnixDomainSockets, used by the JDK's NIO pipe on Windows); `-Djdk.net.unixdomain.tmpdir=C:\Temp\jdk-uds` fixed it. If it also happens in Anson's terminal, add that flag via `JAVA_TOOL_OPTIONS` or `.mvn/jvm.config`.
Why: may be specific to Claude's sandbox; don't add a workaround for a problem not yet seen by the user.
Rejected: baking the flag in now.  ADR: none.  Decided by: Claude.

## D-016 (2026-12-11, task M0.2) Postgres image pinned to major 18
Decision: `image: postgres:18` in docker-compose.yml (resolved to 18.7 on 2026-12-11). Data volume mounted at `/var/lib/postgresql` (the Postgres 18 image layout). M0.3 Testcontainers reads the same tag.
Why: 18 is the version BUILD-PROMPT targets and is mature; Flyway and drivers lag a new major. Pinning the major gets patch fixes on pull, never a surprise major upgrade.
Rejected: `postgres:19` (too new for Flyway support); `latest` (major can change under you); a full patch pin like `18.7` (more churn, no gain for a dev DB).  ADR: none.  Decided by: Claude, approved by Anson.

## D-017 (2026-12-11, task M0.2) Secrets file is named `.env`, not `.env.local`
Decision: Compose and scripts/db-*.ps1 read `.env` in the repo root. Anson renamed his `.env.local` to `.env`.
Why: `docker compose` reads `.env` automatically; any other name would need `--env-file` on every command, and the 7A.2 commands should work as typed.
Rejected: teaching the scripts to read `.env.local`.  ADR: none.  Decided by: Claude, approved by Anson.

## D-018 (2026-12-11, task M0.2) Init script turns off statement logging before CREATE ROLE
Decision: db/init/01-roles.sh runs `SET log_statement = 'none';` before `CREATE ROLE ... PASSWORD`.
Why: the server runs with `-c log_statement=ddl`, and the init step uses the same flags, so the first live run printed the ledger_app password into `docker compose logs`. Found and fixed in M0.2; checked on a throwaway stack (no statement logged). The leaked line lived only in that container's log, removed by `docker compose down`.
Review follow-up (PR #2): also `SET log_min_error_statement = 'panic'`, because a *failing* statement is logged with its full text even when `log_statement` is off. The leaked password was not rotated: the DB is local-only and the log is gone; rotate with `ALTER ROLE ledger_app PASSWORD ...` plus `.env` if wanted.
Rejected: dropping `log_statement=ddl` (useful for learning, as BUILD-PROMPT suggests); creating the role with a pre-hashed password (more moving parts).  ADR: none.  Decided by: Claude.

## D-019 (2026-12-11, task M0.2) Autonomous mode: no questions, Claude reviews and merges PRs
Decision: Claude no longer asks Anson explain-back or check-in questions; explain-back questions go to docs/EXPLAIN-BACK.md for later study. Claude commits, pushes, opens PRs, reviews each with the `/pr-review-toolkit:review-pr` skill, fixes findings, squash-merges, and continues to the next task until the project is done. A PR may cover several related tasks. Supersedes the "Anson merges" part of D-010.
Why: Anson's own chat message on 2026-12-11 ("You can commit you can PR to main and then review the PR using ... /pr-review-toolkit:review-pr ... accept it ... and then move forward with the next few tasks ... just complete the whole project"); this is his in-the-moment permission under his global "never commit or push unless I ask" rule. He prefers to pick the important questions himself after the build.
Rejected: keep per-task chat quizzes and manual merges.  ADR: none.  Decided by: Anson.

## D-020 (2026-12-11, task M0.3) Own property-test helper, not jqwik
Decision: `support/PropertyCheck` (seeded, replayable with -Dprop.seed/-Dprop.tries, default 500 tries) with its own self-test.
Why: BUILD-PROMPT 7.1; jqwik does not target JUnit 6 and asks not to be used by AI agents.
Rejected: jqwik; unseeded loops.  ADR: docs/adr/0004-own-property-test-helper.md.  Decided by: BUILD-PROMPT, implemented by Claude.

## D-021 (2026-12-11, task M0.3) JVM runs in UTC
Decision: `LedgerApplication.main` sets the default TimeZone to UTC; surefire runs tests with `-Duser.timezone=UTC`. Asia/Kolkata is used only for business-day rules (M4.4).
Why: first Testcontainers run failed with `FATAL: invalid value for parameter "TimeZone": "Asia/Calcutta"`: Java on Windows maps "India Standard Time" to the old alias Asia/Calcutta (JDK lib/tzmappings), pgjdbc sends it at login, and the postgres:18 Docker image (Debian tzdata without legacy links) rejects it. UTC also matches "all timestamps UTC" (BUILD-PROMPT 5.3).
Rejected: setting Asia/Kolkata as JVM zone (mixes storage and display); pgjdbc `options=-c TimeZone=UTC` (leaves Java-side defaults inconsistent).  ADR: none.  Decided by: Claude.

## D-022 (2026-12-11, task M0.3) Owner for migrations, ledger_app at runtime, in dev and tests
Decision: dev: `spring.datasource` = ledger_app, `spring.flyway.user/password` = owner (Boot derives the Flyway connection from the datasource URL); values come from the repo-root `.env` via `spring.config.import` (`optional:file:../.env[.properties]`). Tests: `@ServiceConnection(type = FlywayConnectionDetails.class)` on a Testcontainers Postgres (owner) plus a `JdbcConnectionDetails` bean for ledger_app; the container runs the same `db/init/01-roles.sh` and the image tag is read from docker-compose.yml. The dev datasource block is off under the `test` profile (`@IntegrationTest` sets it), so a test can never reach the Compose DB.
Why: tests then exercise the real grants (a missing GRANT fails in tests, not in prod), and the tag cannot drift.
Rejected: plain `@ServiceConnection` (app would run as superuser in tests); `@DynamicPropertySource` (BUILD-PROMPT asks for @ServiceConnection).  ADR: none.  Decided by: Claude.

## D-023 (2026-12-11, task M0.3) ArchUnit engine rule allows an empty package until M5.2
Decision: the engine-purity rule uses `allowEmptyShould(true)` because `reconciliation.engine` does not exist yet; a second test checks the rule fires on a deliberately impure fixture class, so it is never vacuous.
Why: ArchUnit fails rules that match no classes by default.
Rejected: a placeholder engine class.  ADR: none.  Decided by: Claude. Follow-up: drop allowEmptyShould in M5.2.

## D-024 (2026-12-11, task M0.4) CI workflow and action pins
Decision: `.github/workflows/ci.yml` on push to main and on PRs: job `backend` (Temurin 25, `./mvnw -B spotless:check`, `./mvnw -B verify` with Testcontainers on the runner's Docker). `.github/workflows/secrets.yml` (PR #3 review): gitleaks-action v3 on every push to any branch and on PRs (scans the commits each one adds), plus weekly and manual runs that scan the whole history; PR comments off. Actions pinned to major tags: checkout@v7, setup-java@v6, gitleaks-action@v3 (latest releases on 2026-12-11). Least permissions: contents read (+ pull-requests read for gitleaks).
Why: BUILD-PROMPT 7.3 and M0.4. Personal-account repo, so gitleaks needs no license. Local scan before push: gitleaks v8.30.1 Docker image, "no leaks found".
Rejected: pinning actions by commit SHA (more churn for a learning repo); CI against the Compose DB (never).  ADR: none.  Decided by: Claude.

## D-025 (2026-12-11, task M1.1) Schema style: identity keys, TEXT + CHECK for enums, column-level UPDATE grant
Decision: `BIGINT GENERATED ALWAYS AS IDENTITY` primary keys; enum-like columns (`role`, `type`, `kind`) are `TEXT` with a `CHECK (... IN (...))`; `accounts_owner_matches_type` ties `owner_user_id IS NULL` to OUTSIDE; the single OUTSIDE row is a partial unique index over a constant; `GRANT UPDATE (balance, entry_seq) ON accounts TO ledger_app` (column-level, so the app cannot re-own an account). `created_at` defaults to `clock_timestamp()`.
Why: CHECK lists are easy to read and to extend in a new migration (Postgres enum types cannot drop values); the column grant is defence in depth for BOLA-style bugs.
Rejected: Postgres ENUM types; table-level UPDATE on accounts.  ADR: docs/adr/0002-bigint-paise.md (money type).  Decided by: Claude.

## D-026 (2026-12-11, task M1.1) Demo users seeded from .env with BCrypt; spring-security-crypto added early
Decision: `UserSeeder` creates asha and ravi (USER, one account each) and staff (STAFF) on dev start-up (`DevUserSeedRunner`, profile `!test`), passwords from `LEDGER_SEED_USER_PASSWORD` / `LEDGER_SEED_STAFF_PASSWORD` (mapped in application.yml because a `.env` properties import is not relaxed-bound); skipped with a warning when unset; idempotent (`ON CONFLICT (username) DO NOTHING`). BCrypt comes from `spring-security-crypto` now (part of the pre-approved Spring Security); the full starter arrives in M4.1.
Why: M1.1 done_when asks for seed users with passwords from the environment; hashing must exist from the first row.
Rejected: plaintext or hard-coded demo passwords; seeding in a Flyway migration (passwords would sit in the repo).  ADR: none.  Decided by: Claude.

## D-027 (2026-12-11, task M1.2) statements and statement_lines created in M1.2 (V5), upload in M5.1
Decision: V5 creates `statements` (file_sha256 unique) and `statement_lines` (bank_line_id unique) per BUILD-PROMPT 5.3, with the same append-only triggers; M5.1 only adds the upload path.
Why: M1.2 done_when requires immutability triggers on statement_lines; the table shape is fully specified, so creating it now avoids a half-met task.
Rejected: deferring the statement_lines triggers to M5.1.  ADR: none.  Decided by: Claude.

## D-028 (2026-12-11, task M1.3) Zero-sum check: two deferred constraint triggers, one function
Decision: `ledger_check_transfer_balanced()` checks `count(*) >= 2 AND sum(amount) = 0` for one transfer; it runs from `entries_zero_sum` (AFTER INSERT ON entries, per row) and `transfers_have_entries` (AFTER INSERT ON transfers, per row), both `DEFERRABLE INITIALLY DEFERRED`; errors use SQLSTATE 23514 (check_violation). Immutability errors use 23000 (integrity_constraint_violation). Both map to Spring's DataIntegrityViolationException.
Why: a transfer with zero entries sums to zero and fires no entry trigger, so the transfer-level trigger is needed (BUILD-PROMPT 5.4 item 2). The per-row check runs twice per transfer; the (transfer_id, account_id) unique index makes it an index lookup.
Rejected: a statement-level trigger with transition tables (cannot be deferred); checking only in Java.  ADR: none.  Decided by: Claude.

## D-029 (2026-12-11, task M1 review) Entries only in the transfer's own transaction (V6); no savepoints on the money path
Decision: V6 adds `entries_same_tx_as_transfer` (BEFORE INSERT ON entries): the transfer row's `xmin` must equal `pg_current_xact_id()::xid`. V6 also revokes INSERT on `flyway_schema_history` from ledger_app. Consequence: the transfer row is never inserted inside a savepoint, and pgjdbc `autosave` stays `never`; M2.2 uses `INSERT ... ON CONFLICT DO NOTHING` (6.1 note), not a savepoint.
Why: PR #4 review found that a later transaction could add a balanced pair of entries to an old committed transfer (sum still 0, count still >= 2). Shown red first (`entriesCannotBeAddedToAnAlreadyCommittedTransfer` failed), then green with V6. V2-V4 were not edited: they are committed and applied to the dev DB.
Rejected: comparing created_at timestamps (not exact); a "closed" flag on transfers (would need UPDATE on transfers).  ADR: none.  Decided by: Claude (from review).

## D-030 (2026-12-11, task M2.2) Idempotency via INSERT ... ON CONFLICT DO NOTHING RETURNING id, not a savepoint
Decision: step 5 of 6.1 is `INSERT INTO transfers ... ON CONFLICT ON CONSTRAINT transfers_idempotency DO NOTHING RETURNING id`. No row back = the key exists: read it; same request hash = replay (200 + `Idempotent-Replayed: true`, body rebuilt from the stored rows, so it is byte-identical to the first reply); different hash = 409. A concurrent request with the same key waits on the unique index until the first commits, then takes the replay branch.
Why: a failed INSERT aborts the whole Postgres transaction, so "insert, catch, re-read" needs a savepoint; ON CONFLICT avoids the error entirely, and V6 (D-029) requires the transfer row to be inserted outside any savepoint.
Rejected: savepoint + catch unique violation; a SELECT-then-INSERT check (racy).  ADR: none.  Decided by: Claude.

## D-031 (2026-12-11, task M2.1) API details for the transfer path
Decision: (1) Until M4.1 adds login, `initiated_by` is the sender account's owner (a USER can only spend from their own account; the idempotency key is scoped to that user). (2) Request hash = SHA-256 of `kind|from|to|amountPaise|bankReference`; the memo is not part of it (same money movement = same request). (3) Strict JSON: `fail-on-unknown-properties`, no float-to-int, no scalar coercion (`"500"` and `1.5` are 400). (4) Status codes: 201 created, 200 replay, 400 validation (field map in `errors`), 404 unknown account, 409 key reuse, 422 insufficient funds / wrong account type / unknown owner. (5) Errors are ProblemDetail from one `ApiExceptionHandler`; unexpected exceptions are logged and answered with a generic 500; `server.error.include-*` off. (6) Amount arithmetic uses `Math.addExact/subtractExact`.
Why: BUILD-PROMPT 6.1, 6.2, 6.4. Boot 4.2 turns FAIL_ON_UNKNOWN_PROPERTIES off by default and Jackson accepts 1.5 for a long by truncating it, so both had to be switched explicitly.
Rejected: identity from a request header before M4.1 (a client could claim to be anyone).  ADR: none.  Decided by: Claude.

## D-032 (2026-12-11, tasks M3.1-M3.3) Pessimistic sorted row locks; shown red first
Decision: `TransferRepository.readAccounts` = `SELECT ... WHERE id IN (:a, :b) ORDER BY id FOR UPDATE` in READ COMMITTED. Concurrency tests use `support/Race` (one platform thread per task, all released by one CountDownLatch).
Why: M3.1 red run (no lock): DuplicateKeyException on `entries_account_seq` (two transfers took the same entry number; the unique index is all that stopped a lost update). M3.2 red run (FOR UPDATE in argument order): 75 `deadlock detected` (40P01) in 120 mixed transfers, 38 s. Sorted: T2 and T3 green, 8 s.
Rejected: optimistic version column; SERIALIZABLE + retry; Java/Redis locks.  ADR: docs/adr/0001-locking-strategy.md.  Decided by: BUILD-PROMPT (pessimistic, sorted), confirmed by the red runs.

## D-033 (2026-12-11, task M4.1) Login and authorisation shape
Decision: (1) Spring Security, HTTP Basic against BCrypt hashes in `users`, checked on every request; `SessionCreationPolicy.STATELESS` (no session cookie). (2) 401/403 from the security filters are ProblemDetail (own entry point and access-denied handler) and the 401 sends NO `WWW-Authenticate: Basic`: that header makes a browser pop up its login box and then attach the cached credentials to every request, cross-site forms included. With no session cookie and no browser-cached credentials, a forged cross-site request has none, so CSRF is off. Revisit if the UI ever uses cookies. (Found in PR #7 review: the first version kept the default header.) (3) Roles by URL in `SecurityConfig` (`/admin/**` = STAFF, `/actuator/health` and `/error` public, all else logged in); ownership in the controllers, by comparing the logged-in user's id (`LedgerUser.id()`) with the account's owner, never an id from the client. (4) `GET /accounts/{id}`: owner or STAFF, else 403. `POST /transfers`: only the owner of the from-account, STAFF included (STAFF moves money only through deposits, withdrawals and reversals, BUILD-PROMPT 6.1 step 1); `initiated_by` = logged-in user. (5) `POST /accounts`: a USER opens an account for themself (`ownerUserId` optional, must be their own); STAFF must name a USER owner; accounts never belong to STAFF (422). (6) Unknown account = 404 before the ownership check: it reveals that an id exists, accepted because ids are sequential anyway and the balance is never shown. (7) Tests log in with `fixtures.as(userId)` (skips the password check, fast); `SecurityTest` uses real Basic logins with BCrypt.
Why: BUILD-PROMPT 3 (Basic + seeded users), 6.1, 6.4, M4.1.
Rejected: JWT (learning value is in the ledger, not tokens); 404 for other people's accounts (spec asks for 403); `@PreAuthorize` now (no STAFF-only method yet; M4.2 adds it).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-034 (2026-12-11, task M4.2) Deposits, withdrawals and the audit trail
Decision: (1) `POST /deposits` and `POST /withdrawals` take `{accountId, amountPaise, bankReference, memo}`; `bankReference` is required (1-140 chars, also a CHECK in V3). Deposit = OUTSIDE -> account, withdrawal = account -> OUTSIDE, through the same `TransferService.post` as transfers (same idempotency, locks, funds check). (2) STAFF only, by URL in `SecurityConfig` (`POST /deposits`, `POST /withdrawals`), so the 403 comes from the security filter as ProblemDetail and no `@PreAuthorize`/AccessDeniedException path is needed yet. (3) V7 `audit_log` (append-only: triggers + no UPDATE/DELETE grant). `AuditLog.record` is `@Transactional(MANDATORY)`: it refuses to run outside the caller's transaction. Every new non-TRANSFER posting (deposit, withdrawal, later reversal) writes one row (actor, action = kind, entity `transfer`, entity_id, JSON detail) right after the transfer row and BEFORE the funds check, so a failed action provably rolls its audit row back. Replays write nothing (they do nothing). (4) User-to-user transfers are not audited: the transfers row already records who and what, and they are the hot path.
Why: BUILD-PROMPT 5.3, 6.2, M4.2 ("audit_log row in the same transaction").
Rejected: audit via a separate REQUIRES_NEW transaction or an event listener after commit (could disagree with the ledger); a database trigger on transfers (would not know the actor's intent for later non-ledger actions like explaining a break).  ADR: none.  Decided by: Claude.

## D-035 (2026-12-11, task M4.3) Reversal
Decision: `POST /transfers/{id}/reverse` (STAFF by URL in `SecurityConfig`, `Idempotency-Key` required, no body). `TransferService.reverse` loads the original (404 if none), refuses anything but `TRANSFER` (422 "Cannot reverse": deposits, withdrawals and reversals cannot be reversed), then posts a `REVERSAL` from the original receiver back to the original sender through the normal `post` path: same locks, same funds check (422 if the receiver spent the money; negative balances stay impossible), same audit row. Once only = the `transfers_reverse_once` unique index; a second reversal with another key (also when racing) gets a `DuplicateKeyException` on that index, answered 409. Same key again = normal replay (the idempotency `ON CONFLICT` is checked first). Same key at the same instant can still trip the reverse-once index first (PR #9 review), so `reverse` runs the posting in its own transaction and, after that 409, looks the key up in a new one: same hash = replay. The error is matched by constraint name in the message; the Postgres driver is runtime-scope only. The request hash of a REVERSAL also names the reversed transfer (`...|r<id>`), so one key reused for a different reversal with the same accounts and amount is 409, not a wrong replay; other kinds keep the 5-part string, so stored hashes still match.
Why: BUILD-PROMPT 5.4 (4), 6.2, M4.3; the concurrent case is proven by `ReversalTest.tenReversalsAtOnceReverseOnce`.
Rejected: a "reversed" flag on transfers (needs UPDATE on an append-only table); a SELECT-then-insert check (racy, and it would turn a same-key replay into a 409); letting the receiver go negative (breaks the CHECK and the "never wrong" rule).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-036 (2026-12-11, task M4.4) History paging and as-of balance
Decision: (1) `GET /accounts/{id}/entries?afterSeq=&limit=` is keyset paging on `(account_id, seq)`: `seq > afterSeq ORDER BY seq LIMIT limit+1`; the extra row says whether `nextAfterSeq` is set. `limit` default 50, silently capped at 100; `limit < 1` or `afterSeq < 0` = 400. (2) `GET /accounts/{id}/balance?at=`: ISO-8601 instant (offsets allowed; years 1-9999 only, since Java parses years Postgres cannot store and that was a 500, PR #10 review) or `yyyy-MM-dd` = end of that day in Asia/Kolkata, implemented as start of next day minus 1 microsecond (Postgres keeps microseconds, so nothing falls in between). Balance = `balance_after` of the last entry with `created_at <= at`, `ORDER BY created_at DESC, seq DESC LIMIT 1` (seq breaks same-instant ties), else 0. Both endpoints: owner or STAFF (403 otherwise), 404 first. (3) In-memory models in `account/AsOfBalance` (linear scan, upper-bound binary search, `TreeMap.floorEntry`); property tests show binary = TreeMap = linear and SQL = binary search. (4) Plans captured with 200,000 entries in a rolled-back transaction (`docs/explain/as-of-balance.sql` -> `.txt`): as-of = `Index Scan Backward using entries_account_created_idx`, 2 rows read, 0.1 ms; keyset page = index range on `entries_account_seq`, 50 rows; OFFSET 150 for contrast reads all 200 rows.
Why: BUILD-PROMPT 5.5, 6.2, 6.4 (page cap), M4.4.
Rejected: OFFSET paging (reads and discards skipped rows; rows shift when new entries arrive); `ORDER BY seq DESC` with a `created_at` filter (would walk the seq index backwards over every newer entry); a 400 for limit > 100 (capping is friendlier and still bounded).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-037 (2026-12-11, task M4.5) Integrity check, metrics, T7
Decision: (1) `integrity/BalanceIntegrityJob.check()` runs five SQL rules in ONE `REPEATABLE READ`, read-only transaction (one snapshot for the whole report; each single statement is consistent anyway). `daily()` carries the annotation too: it calls `check()` on `this`, which bypasses the proxy (PR #11 review): cached balance = sum of entries; all entries sum to 0; `balance_after` = running sum (window `sum() OVER (PARTITION BY account_id ORDER BY seq)`); `created_at` never earlier than the previous seq's (`lag()`); entry numbers 1..n and `entry_seq` = n. Up to 50 problems per rule; failures logged at ERROR. Daily `@Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")` and `GET /admin/integrity` (STAFF; always 200 with `ok` + `problems`). (2) Micrometer counters `transfers_posted{kind}` (incremented in `afterCommit`, so rolled-back postings never count) and `idempotent_replays`. `/actuator/metrics` exposed, STAFF only (`/actuator/**` except health). `breaks_open` is a gauge over the breaks table, so it lands in M7.2 with that table. (3) T7 = `RandomOperationsTest`: seeded random runs (12 runs x 10-50 ops over 4 fresh accounts: deposits, withdrawals, transfers, self-transfers, reversals, replays) against a plain-Java model that predicts every 201/200/400/409/422, then balances = model and the integrity check is clean; plus one concurrent run (8 threads x 40 ops) where only 422 may fail and the pool's money = start + net deposits. (4) Integrity tests damage the books inside a transaction the check joins, then roll back.
Why: BUILD-PROMPT 6.3 (T7), 6.5, M4.5.
Rejected: checking in READ COMMITTED (false alarms under load); counting in the service body (would count rolled-back postings); exposing all actuator endpoints (env leaks secrets).  ADR: ADR-0003 (cached balance + integrity job vs derived-only) is written in M9.3 with the benchmark numbers.  Decided by: BUILD-PROMPT + Claude.

## D-038 (2026-12-11, task M4.6) Crash test T4 against the real jar
Decision: (1) `transfer/CrashPoints`: two hooks in `TransferService.post`, after the entries/balances are written (before COMMIT) and in `afterCommit` (before the reply). They call `Runtime.halt(99)` only if the `fault-test` profile is active AND `ledger.fault.point` is `before-commit` or `after-commit`; otherwise they do nothing (`CrashPointsTest`). (2) `CrashIT` runs in Maven's integration-test phase via **maven-failsafe-plugin** (version from the Spring Boot parent; build plugin, no new library), after `package`, so it starts the real jar with `java -jar` as a separate OS process against its own Testcontainers Postgres, in an empty working directory (the app's optional `.env` import can never find the dev file). Variant 1: halt before commit -> client gets an IOException, exit code 99, no transfer row with that key, no new entries, balances unchanged. Variant 2: halt after commit -> money moved once; a healthy server then answers the same key with 200 + `Idempotent-Replayed: true` and the same id, no second movement. Both check that all balances equal their entries and all entries sum to 0. (3) Windows quirk: Java's NIO selector pipe uses a Unix-domain socket in TEMP and fails ("Unable to establish loopback connection") when TEMP is an 8.3 short path (`C:\Users\ANSONM~1\...`); failsafe sets `-Djdk.net.unixdomain.tmpdir=target/`, passed on to the app process.
Why: BUILD-PROMPT 6.3 (T4), M4.6.
Rejected: killing a thread or rolling back by hand inside one JVM (not a crash); `Process.destroyForcibly` from outside at a random moment (not reproducible); running the app from the test classpath (spec says the jar).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-039 (2026-12-11, task M5.1) Statement upload
Decision: `POST /statements` (multipart field `file`, STAFF) and `GET /statements/{id}` (with its lines). `statement/StatementCsv` (pure Java) checks: strict UTF-8 (a BOM is allowed), the exact header `bank_line_id,value_date,amount_paise,reference,description`, exactly 5 fields (RFC 4180-style quotes; no newlines inside fields), `bank_line_id` 1-64 of `[A-Za-z0-9._:/-]` and unique in the file, ISO dates, whole paise `-?[0-9]{1,15}` and not 0, reference <= 140, description <= 500, at most 10,000 rows; all problems listed with line numbers (max 50) in `errors`, and nothing is saved unless the whole file is good. Size: `spring.servlet.multipart` 1 MB (413) plus the same check in the controller. Same file again (SHA-256) = 409; a bank line id from an earlier statement = 409 listing the ids; a race on either unique index = 409. The stored file name is the last path part, control characters removed, max 255.
Why: BUILD-PROMPT 6.2, 6.4, 9.3, M5.1 ("trusting no input").
Rejected: a CSV library (not in section 7; the format is tiny and the parser is a lesson); saving the good rows of a bad file (half a statement reconciles wrongly).  ADR: none.  Decided by: Claude.

## D-040 (2026-12-11, task M5.2) Reconciliation schema and engine contract
Decision: (1) V8 creates all reconciliation tables now (like statements in V5, D-027): `reconciliation_runs` (append-only; counts per run), `matches` (unique LIVE match per line: partial index `WHERE status <> 'REJECTED'`; only FUZZY_REF may be SUGGESTED), `match_entries` (unique live entry: partial index `WHERE NOT released`), `breaks` (type decides which side ids are set; `UNIQUE (type, coalesce(line,0), coalesce(entry,0))` so a re-run never raises a break twice; `ON CONFLICT DO NOTHING`). Each table allows one human decision only, by column grants AND one trigger function per table: match SUGGESTED -> CONFIRMED/REJECTED with decided_by/at; entry released only after its match was rejected (an AFTER trigger releases them, so they cannot disagree); break OPEN -> EXPLAINED with note/by/at. Inserts must start at the beginning of the path too (BEFORE INSERT triggers: no released entry, no pre-explained break; CHECK: a decided FUZZY_REF names its decider), PR #13 review. No DELETE/TRUNCATE anywhere. `match_entries.released` is a small extra over BUILD-PROMPT's UPDATE list (accounts, breaks, matches), needed so a rejected suggestion frees its entry. (2) Engine `reconciliation/engine` is pure Java (ArchUnit): `Reconciler.reconcile(lines, entries, Settings)` -> `Result(matches, breaks)`, deterministic (works in id order, rejects duplicate ids), each line/entry used at most once. EXACT = HashMap (normalized reference, amount) -> queue of entries; extras go on; empty references never match exactly. `References.normalize` = uppercase letters and digits only. (3) Service: one run at a time (`pg_advisory_xact_lock`), loads the statement's lines not in a live match and the OUTSIDE entries of deposits/withdrawals booked (Kolkata date) within the statement's dates +- the window and not in a live match; bank view amount = -(OUTSIDE amount). Run row counts = NEW matches and NEW breaks (breaks an earlier run raised are skipped); `started_at` = database clock after the lock; the entry date range compares `created_at` itself (index-friendly); audit row `RECONCILE`. CSV control characters (NUL, stray CR) are refused with a line number. (4) Shared test database: other tests leave unmatched deposits, so reconciliation tests use unique references and amounts and assert only on their own rows (T8 gets its own database in M7.3).
Why: BUILD-PROMPT 5.3, 9.3, M5.2.
Rejected: deleting rejected matches (history); one generic trigger function (PL/pgSQL does not short-circuit `OLD.released` on other tables); Java-side locking for concurrent runs.  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-041 (2026-12-11, tasks M6.1-M7.2) The full matching pipeline
Decision: `Reconciler` runs EXACT -> duplicate set-aside -> AMOUNT_DATE -> FUZZY_REF -> GROUP -> leftovers, each on what the earlier steps left. (1) Duplicates (same normalized reference, amount and value date as a line matched now or in an earlier run) become DUPLICATE_BANK_LINE right after EXACT, before any guessing step could pair the copy with an unrelated same-amount entry. (2) AMOUNT_DATE: both lists sorted by (amount, date, id), one forward-only pointer `lo` per walk (two pointers), window +-3 days; a pair matches only if each is the other's ONLY candidate. (3) FUZZY_REF: amount buckets (HashMap by amount), Levenshtein on normalized references, 1 <= d <= 2 AND the longer reference has >= 3 characters per edit ("A1" vs "B2" never), unique on both sides, SUGGESTED only; no date rule. `EditDistance.table` (2D) and `.rolling` (two rows, O(min) space) are both kept and property-tested equal. (4) GROUP: candidates = same direction, smaller than the line, within the window, not rejected, the 20 closest by date (then id); `SubsetSum.find` (largest first, prune on overshoot and on "the biggest k left cannot reach it") for groups of 2-5, stops at 2 solutions: 1 = CONFIRMED GROUP match, 2 = AMBIGUOUS_GROUP break (the entries stay for others). (5) Leftovers: same normalized reference with a different amount = AMOUNT_MISMATCH (one break with both ids), then MISSING_IN_LEDGER / MISSING_AT_BANK. (6) History: pairs a human rejected are never proposed by any step again. (7) Service loads entries within the statement dates +- `lookaroundDays` (7), wider than the 3-day matching window: with surest-first order a same-amount typo inside the window is confirmed by AMOUNT_DATE; FUZZY_REF exists for the ones AMOUNT_DATE cannot take (booked days off, or several same-amount candidates), and it can only see them if they are loaded.
Why: BUILD-PROMPT 9.2, 9.3, M6-M7.2.
Rejected: FUZZY before AMOUNT_DATE (spec says surest first); letting AMOUNT_DATE ignore pairs whose references differ (bank references often differ from ours entirely); all-pairs edit distance (O(n x m) string comparisons).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-042 (2026-12-11, task M7.2) Review API, break life cycle, monotonic entry time
Decision: (1) `GET /matches?status=` (default SUGGESTED), `GET /matches/{id}`, `POST /matches/{id}/confirm|reject` (409 unless SUGGESTED, 404 unknown; reject frees the entries via the V8 trigger); `GET /breaks?status=&type=` (newest 200 + counts per status and per open type), `GET /breaks/{id}` (break, its line/entry, up to 20 unmatched candidate entries: same amount in the window or same normalized reference), `POST /breaks/{id}/explain {note 1-1000}` (409 if already explained). Each decision writes an audit row in its transaction. All STAFF. (2) When a run makes a SURE match (not a suggestion) for a line or entry that has an OPEN break from an earlier run, that break is closed (EXPLAINED, note "Matched (RULE) in reconciliation run N", by the staff member who ran it); a suggestion closes them only when a human confirms it. (PR #14 review: closing them for a pending suggestion that was then rejected left the line with no open break, and `breakExists` stopped later runs raising one.) (3) `breaks_open` gauge reads `count(*)` at every scrape. (4) Hardening found while testing: one full run saw the integrity check report OUTSIDE seq 134 earlier than seq 133 (not reproducible; the Docker/WSL2 VM clock can step back). Entries now get `created_at = GREATEST(clock_timestamp(), previous entry's created_at)` (one unique-index lookup), so per-account time never goes backwards even if the server clock does; `IntegrityTest.aClockThatStepsBackCannotMakeTimeGoBackwardsInTheLedger`.
Why: BUILD-PROMPT 5.5, 6.2, 9.1, 9.3.
Rejected: deleting stale breaks (history); relaxing the integrity rule (it exists to catch exactly this).  ADR: none.  Decided by: Claude.

## D-043 (2026-12-11, task M7.3) Seeded generator, T8 and demo data
Decision: (1) `reconciliation/demo/ScenarioGenerator` (pure, seeded `L64X128MixRandom`): an opening float, 12 random clean matches (every 4th a withdrawal), plus hand-picked planted items: normalization-only difference (EXACT), bank's own reference 2 days later (AMOUNT_DATE), swapped digits INV-1032/INV-1023 with the bank date 5 days off (FUZZY_REF suggestion), decoy INV-1024 with its exact partner at the typo's amount, one reference with two amounts, a unique group 50,017 + 40,031 + 60,029 = 150,077, and the five problems (MISSING_IN_LEDGER, MISSING_AT_BANK, AMOUNT_MISMATCH 330,000 vs 329,500, DUPLICATE_BANK_LINE copy of the first clean line, AMBIGUOUS_GROUP 100,000 = 30,000 + either 70,000). The ground truth includes the consequence of not guessing: the three ambiguous candidates are MISSING_AT_BANK until a human decides. References carry a seed suffix, bank line ids a seed prefix. CSV text fields are quoted. (2) `ScenarioLoader` books the ledger side through `TransferService.post` (idempotency keys `prefix-seed-key`). (3) T8 (`T8ReconciliationTest`) books, uploads the CSV through the API, reconciles, and compares matches and breaks with the ground truth EXACTLY; `@TestPropertySource` gives it its own Spring context and so its own empty Testcontainers database. Files kept in `target/t8/`. `ScenarioGeneratorTest` also runs the pure engine on 200 random seeds against the ground truth. (4) Demo: profile `demo` (`DemoDataRunner`, after the user seeder) books seed `ledger.demo.seed` (default 20261211) into a new account for asha and writes `demo-data/seed-<seed>/statement.csv` + `ground-truth.json` (git-ignored); refuses a seed already loaded, and refuses while an earlier demo seed still has unmatched entries (its amounts would join the candidate pools and make the ground truth wrong; PR #15 review); files are written before anything is booked.
Why: BUILD-PROMPT 6.3 (T8), 9.3, M7.3, M8.2 ("works against the seeded data").
Rejected: random planted amounts (accidental subset sums would make T8 flaky); T8 in the shared test database (other tests' unmatched deposits would add breaks).  ADR: none.  Decided by: BUILD-PROMPT + Claude.

## D-044 (2026-12-11, tasks M8.0-M8.1) UI libraries and visual design
Decision: (1) Libraries: `/pick-ui-library` is not installed on this machine, so the BUILD-PROMPT 8.2 fallback picks are used: @base-ui/react 1.9 (primitives), sonner 2 (toasts), clsx + class-variance-authority, next-themes; plus TanStack Query 5, openapi-fetch 0.17 + openapi-typescript 7, Playwright 1.66 + @axe-core/playwright 4.14 (general knowledge, not the curated list). Scaffolded with create-next-app 16.5.1 (Next 16.5, React 19.3, Tailwind 4.3, ESLint 10, TypeScript 5: TypeScript 7 is the new native compiler and Next's type checking still targets 5). Next's generated `review-ui/AGENTS.md` is kept (Next re-creates it). Unit tests run on the Playwright runner (`--project=unit`): no extra test library. (2) Visual design, planned with the frontend-design skill against the brief: subject = an Indian bank back office clearing breaks one after another; quiet and dense. Palette: paper #F6F7F5 (cool, not cream), surface #FFFFFF, ink #1C2321, rules #D9DEDB, one accent ledger-book green #1D6B5F; status colours only for meaning and always with a text label: open #9A4A07, suggested #5A48B0, explained #3F6B47, error #B3261E; a matching dark set. Type: IBM Plex Sans (UI) + IBM Plex Mono with tabular figures (amounts, references, ids). The one memorable element: the money column ruled like an account book (a double ledger-green rule on its left, rupee amounts right-aligned with lakh grouping). No cards, no shadows, no uppercase eyebrows; sentence case. (3) Money: `formatPaise` formats the digits as a decimal STRING with `Intl.NumberFormat('en-IN', INR)`, never a float. (4) Credentials: a module variable in `api/client.ts` + React state; never stored.
Why: BUILD-PROMPT 7.2, 8.1-8.3, M8.0-M8.1.
Rejected: the scaffold's Geist fonts and default palette (generic); Vitest/Jest (not on the approved list).  ADR: none.  Decided by: Claude (D-019); Anson to confirm the library picks (M8.0).

## D-045 (2026-12-11, task M8.1) API contract for the UI
Decision: springdoc-openapi 3.2.1 (`/v3/api-docs`, Swagger UI at `/swagger-ui.html`, both public; the document declares HTTP Basic). `review-ui/openapi.json` is a committed snapshot; `OpenApiSnapshotTest` fails when the live document differs (re-run with `-Dopenapi.write=true`, then `npm run gen:api`), so the UI types cannot drift. Generating it showed a real clash: two records named `EntryView` (transfer and review) became one schema, so the review records are now `BankLineView` and `BookEntryView`. CORS: only `ledger.ui.origin` (default http://localhost:3000), methods GET/POST/OPTIONS, headers Authorization/Content-Type/Idempotency-Key, exposes Location/Idempotent-Replayed, no credentials mode (the UI sends the Basic header itself). Spring Security's `cors()` picks the bean by its name `corsConfigurationSource`.
Why: BUILD-PROMPT 6.2, 7.1, M8.1.
Rejected: generating types from a running server (needs the API up in every build); `allowCredentials` (no cookies are used).  ADR: none.  Decided by: Claude.

## D-046 (2026-12-11, tasks M8.2-M8.3) Review screens
Decision: (1) Routes: `/` breaks list, `/breaks/[id]` break detail, `/suggestions` and `/matches/[id]` for FUZZY_REF suggestions (confirm/reject). Every page renders `AppShell` (sign-in gate, nav, theme toggle, sign out). Cache Components (Next 16 default in this scaffold): reading the URL (`useParams`, `usePathname`) is request data, so dynamic pages wrap the shell in `<Suspense>`. (2) List: status toggle (Open/Explained/All with counts), type filters with open counts, table sorted by date (bank value date, or the entry's Kolkata booking day) then id; money column ruled as in D-044; skeleton rows, empty text with a next step, error with retry. Keyboard: `j`/`k` move focus between row links (no animation), Enter opens (native link), shortcuts ignored while typing. (3) Detail: bank line and ledger side by side; the ledger side is the break's entry, or up to 20 candidates; a field that differs from the bank (amount, Kolkata day, normalized reference) gets the highlight colour AND the words "differs from the bank". Explain form: required note (checked in the UI and by the API), `e` focuses it, `Esc` blurs a field or goes back. Notes and references are rendered as text. Toasts follow the theme. Rule names in words (Exact, Amount and date, Similar reference, Group). (4) TanStack Query refetches every breaks/match query after each decision. (5) `scripts/review-stack.ps1`: throwaway Postgres on 5434 with test-only passwords, the jar with the demo profile, statement uploaded and reconciled (19 matched, 1 suggested, 8 breaks = the ground truth); used for the manual check and for M8.4. `.claude/launch.json` starts the UI dev server.
Why: BUILD-PROMPT 8.1, M8.2-M8.3; frontend-design and emil-design-eng guidance (no motion on keyboard actions, press feedback on buttons, hover only for real pointers).
Rejected: a data grid library (not on the list); navigating rows with arrow keys only (brief asks for j/k); base-ui Select for two filters (native controls are accessible and lighter).  ADR: none.  Decided by: Claude.
