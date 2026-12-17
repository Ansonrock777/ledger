# Ledger (Project A)

Double-entry ledger with reconciliation. Learning project: Anson must be able to
explain and change every part with AI off. Coach first, coder second.

## Source of truth
- What to build: docs/BUILD-PROMPT.md (read-only; never edit).
- Task list: docs/tasks.json (only change status, passes, notes).
- Handoff: PROGRESS.md (read the newest 2 entries at the start of every session).
- Decisions: docs/DECISIONS.md and docs/adr/.

## Session routine (every session)
1. Read this file, PROGRESS.md (newest 2), docs/tasks.json; git status; git log --oneline -10.
2. Run the tests. Fix anything red first.
3. One task only. Plan mode if it touches more than 2 files or has a design choice.
4. Explain briefly, then code. Tests with the code. Red first for M3.
5. Run every check below and show the real output.
6. Write the task's explain-back questions into docs/EXPLAIN-BACK.md (do not ask Anson);
   update LEARNING-LOG.md, tasks.json, DECISIONS.md, PROGRESS.md.
7. Ship it (see Git workflow) and move straight on to the next task.

## Working mode (Anson, 2026-12-11, D-019)
- Do not ask Anson questions. No explain-back quizzes in chat, no "shall I?" check-ins.
  Decide with sensible defaults, log the decision in DECISIONS.md, keep going.
- Explain-back and break/change questions go into docs/EXPLAIN-BACK.md, grouped by task.
  Anson studies them after the project is done.
- Keep going task after task until the project is complete. Stop only for something only
  Anson can do (e.g. a secret, a manual GUI step) or a safety rule below.

## Explaining concepts (Anson, 2026-12-16)
- Use examples with "user 1", "user 2" (not personal names), never bare lists of amounts.
- Keep it to 1-2 sentences unless Anson asks to elaborate.
- Explain as if to a five-year-old, with an example. This applies to docs/concepts notes too.

## Git and GitHub workflow (PRs only)
- Repo: github.com/Ansonrock777/ledger (public).
- Never commit to or push `main` directly. Every change reaches `main` through a pull request.
- Branch from up-to-date `main` (`feat/M2.2-idempotency`, `fix/...`, `chore/...`, `docs/...`).
  One PR may hold one task or a few related tasks (e.g. a milestone); not every step needs a commit.
- Claude may commit, push and open the PR without asking (Anson, 2026-12-11).
- Before merging: all checks green, then review the PR with the `/pr-review-toolkit:review-pr`
  skill, fix every real finding, re-run checks.
- Then Claude squash-merges the PR itself (`gh pr merge --squash --delete-branch`),
  runs `git switch main; git pull`, and starts the next task. Never enable auto-merge.
- Exception: the very first bootstrap commit (S0) was pushed to `main` to create the base branch.

## Commands (backend: run from ledger-api/, Windows: .\mvnw.cmd)
- Format check: .\mvnw.cmd spotless:check   (fix: .\mvnw.cmd spotless:apply)
- All backend checks: .\mvnw.cmd verify   (needs Docker Desktop running: Testcontainers)
- Run API: .\mvnw.cmd spring-boot:run   (health: http://localhost:8080/actuator/health)
- DB (from M0.2, repo root): scripts/db-up.ps1 | scripts/db-down.ps1 | scripts/db-psql.ps1 [-As app]
  (reset = scripts/db-reset.ps1, deletes the volume: ask Anson first)
- If Claude's shell still shows Java 24: set JAVA_HOME to the Temurin 25 folder first.
- CI: .github/workflows/ci.yml (backend spotless + verify), secrets.yml (gitleaks, every push).
  Local secrets scan of committed history: docker run --rm -v "${PWD}:/repo" zricethezav/gitleaks:v8.30.1 git /repo
- Frontend (review-ui/): npm run lint | npm run typecheck | npm run build | npx playwright test

## Hard rules
- Money is BIGINT paise. Never float, double or BigDecimal in the money path.
- Raw SQL with JdbcClient on the money path; parameterised only.
- Never edit an applied Flyway migration; add a new one (hook in .claude/settings.json blocks it).
- reconciliation/engine has no Spring, JDBC or Jackson imports (ArchUnit enforces).
- Tests never touch the Compose dev database; Testcontainers only. Spring tests use
  `@IntegrationTest` (support/); the test classpath forces the `test` profile (no dev datasource).
- Never weaken, skip or delete a test to make it pass.
- Conventional Commits. Never add Claude as a co-author (no Co-Authored-By line).
- Dependencies listed in BUILD-PROMPT section 7 are pre-approved. Still ask before: a dependency
  outside section 7, editing .env, deployment config, deleting user files, big renames,
  major upgrades, destructive migrations, docker compose down -v on the dev volume.
- Postgres in local Docker only. No Supabase, no cloud DB.
- If BUILD-PROMPT is wrong or unclear: stop, explain, recommend, log the decision.

## Where things live
- API code: ledger-api/src/main/java/io/github/ansonrock777/ledger/...
- Engine: .../reconciliation/engine/ (pure Java)
- Migrations: ledger-api/src/main/resources/db/migration/
- Property-test helper: ledger-api/src/test/java/.../support/
- UI: review-ui/   Benchmark: bench/   Scripts: scripts/ (PowerShell; hooks in scripts/hooks/)

## Decisions so far (full list in docs/DECISIONS.md)
- Java 25, Spring Boot 4.x (pin at M0.1), Postgres 18 (pin at M0.2), Maven wrapper.
- HTTP Basic + seeded users. Rupees only (paise). Timezone Asia/Kolkata.
- All changes to main via PRs; Claude reviews with pr-review-toolkit and merges (D-010, D-019).

## Lessons (add a line whenever Anson corrects the same thing twice)
- Stage files by name, never `git add -A` (it swept in stray AGENTS.md and .codex/ in M0.1).
- Write files as UTF-8 without BOM; PowerShell 5.1 Get-Content/Set-Content garble non-ASCII.
- `gh pr merge --delete-branch` also deletes the LOCAL branch: to move stacked work onto main
  afterwards, stash, then `git switch -C <branch> origin/main` (or rebase --onto using a SHA), then pop.
- Windows: if TEMP is an 8.3 short path (C:\Users\ANSONM~1\...), Java NIO selectors (HttpClient, Tomcat)
  fail with "Unable to establish loopback connection"; pass -Djdk.net.unixdomain.tmpdir=<plain path>.
- Files here are CRLF after Spotless/Git: scripted find-and-replace must match CRLF (or use the Edit tool).
- Test refusals (statements expected to fail) run inside a transaction that is rolled back, so a
  regressed guard cannot leave bad rows in the shared test database.
