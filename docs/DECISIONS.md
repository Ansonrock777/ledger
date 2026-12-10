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
