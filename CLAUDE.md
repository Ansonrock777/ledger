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
4. Explain, trace by hand, then code. Tests with the code. Red first for M3.
5. Run every check below and show the real output.
6. Explain-back, update LEARNING-LOG.md, tasks.json, DECISIONS.md, PROGRESS.md.
7. Suggest a Conventional Commit message. Wait. Then suggest /clear.

## Git and GitHub workflow (PRs only)
- Repo: github.com/Ansonrock777/ledger (private until M9).
- Never commit to or push `main` directly. Every change reaches `main` through a pull request.
- Per task: branch from up-to-date `main` (`feat/M2.2-idempotency`, `fix/...`, `chore/...`, `docs/...`),
  commit there (one Conventional Commit per task), push the branch, open a PR into `main`.
- Every PR is reviewed together with Anson before merging: walk him through the diff,
  the checks' output and the task's done_when list, and fix what he raises.
- Never merge a PR yourself; Anson merges after the review. Never enable auto-merge.
- Commit, push and PR creation still only happen when Anson asks in that moment.
- Exception: the very first bootstrap commit (S0) was pushed to `main` to create the base branch.

## Commands (backend: run from ledger-api/, Windows: .\mvnw.cmd)
- Format check: .\mvnw.cmd spotless:check   (fix: .\mvnw.cmd spotless:apply)
- All backend checks: .\mvnw.cmd verify
- Run API: .\mvnw.cmd spring-boot:run   (health: http://localhost:8080/actuator/health)
- DB (from M0.2): docker compose up -d | scripts/db-psql.ps1
- If Claude's shell still shows Java 24: set JAVA_HOME to the Temurin 25 folder first.
- Frontend (review-ui/): npm run lint | npm run typecheck | npm run build | npx playwright test

## Hard rules
- Money is BIGINT paise. Never float, double or BigDecimal in the money path.
- Raw SQL with JdbcClient on the money path; parameterised only.
- Never edit an applied Flyway migration; add a new one (hook in .claude/settings.json blocks it).
- reconciliation/engine has no Spring, JDBC or Jackson imports (ArchUnit enforces).
- Tests never touch the Compose dev database; Testcontainers only.
- Never weaken, skip or delete a test to make it pass.
- Never commit or push unless Anson asks in that moment. Conventional Commits.
  Never add Claude as a co-author (no Co-Authored-By line).
- Ask before: new dependency not in BUILD-PROMPT section 7, editing .env,
  CI changes after M0, deployment config, deleting files, big renames,
  major upgrades, destructive migrations, docker compose down -v.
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
- All changes to main via reviewed PRs (D-010).

## Lessons (add a line whenever Anson corrects the same thing twice)
- Stage files by name, never `git add -A` (it swept in stray AGENTS.md and .codex/ in M0.1).
- Write files as UTF-8 without BOM; PowerShell 5.1 Get-Content/Set-Content garble non-ASCII.
