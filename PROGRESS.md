# Progress log

Newest entry at the top. One entry per session (template: docs/BUILD-PROMPT.md Appendix C).

## 2026-12-10 Â· Session 1 Â· Task M0.1 Backend skeleton and version pins Â· done (awaiting explain-back, commit, PR)
Done: branch feat/M0.1-backend-skeleton. Maven wrapper 3.3.4 (official only-script files, Maven 3.9.16 zip SHA-256 pinned), pom (Boot 4.2.0, Java 25, webmvc, actuator, webmvc-test, Spotless + palantir), LedgerApplication, application.yml (only health exposed), HealthEndpointTest, .env.example, README stub.
Checks: spotless:check BUILD SUCCESS; verify BUILD SUCCESS (Tests run: 1, Failures: 0); java -jar + GET /actuator/health -> HTTP 200 {"groups":["liveness","readiness"],"status":"UP"}.
Warnings (harmless, not fixed): Spotless sun.misc.Unsafe deprecation on Java 25; Mockito self-attaching notice (revisit when Mockito is used).
Problem seen: first java -jar run failed with SocketException "Invalid argument: connect" (JDK UnixDomainSockets under long Windows temp path); fixed with -Djdk.net.unixdomain.tmpdir=C:\Temp\jdk-uds. Possibly sandbox-only, see D-015.
Decisions: D-012 to D-015.
Learning: Maven wrapper, Boot parent/starters = explained (light concepts, no full explain-back).
Half-done: none.
Next: M0.2 Postgres in Docker.
Open questions for Anson: does .\mvnw.cmd spring-boot:run start cleanly in your own terminal?

## 2026-12-10 Â· Session 0 Â· Task S0 Bootstrap memory files Â· done (committed 8a3bce5, pushed to main)
Done: private GitHub repo Ansonrock777/ledger created; git init (branch main, remote origin, no commit); .gitignore, .gitattributes; docs/BUILD-PROMPT.md copied; .claude/rules/{backend,migrations,frontend}.md; docs/tasks.json seeded (36 tasks); docs/DECISIONS.md D-001 to D-011; LEARNING-LOG.md; empty docs/adr and docs/concepts; CLAUDE.md approved (with PR-only workflow); .claude/settings.json and scripts/hooks/block-applied-migration.ps1 approved and written.
Checks: no application code yet, so no build. tasks.json parses (36 tasks, all depends_on valid). Migration hook tested on a dummy file: untracked exit 0, tracked exit 2, non-migration exit 0; dummy removed.
Environment: Java 24.0.2 (needs JDK 25), Docker 28.0.4 installed but daemon not running, Node 22.14.0, npm 11.4.2, git 2.48.1, no global Maven (wrapper). Skills present: frontend-design, emil-design-eng, design-taste-frontend, context7-mcp, design:accessibility-review. Missing: pick-ui-library. context7 MCP needs /mcp sign-in.
Decisions: D-001 to D-011.
Learning: none yet.
Half-done: first commit not made (bootstrap commit goes straight to main per D-010; every later change via PR).
Next: M0.1 on a branch (feat/M0.1-backend-skeleton). Before M0.1: install JDK 25, start Docker Desktop.
Open questions for Anson: say "commit" (and "push" for the bootstrap commit to main).
