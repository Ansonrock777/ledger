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
