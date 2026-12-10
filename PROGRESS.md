# Progress log

Newest entry at the top. One entry per session (template: docs/BUILD-PROMPT.md Appendix C).

## 2026-12-10 · Session 0 · Task S0 Bootstrap memory files · done (awaiting commit)
Done: private GitHub repo Ansonrock777/ledger created; git init (branch main, remote origin, no commit); .gitignore, .gitattributes; docs/BUILD-PROMPT.md copied; .claude/rules/{backend,migrations,frontend}.md; docs/tasks.json seeded (36 tasks); docs/DECISIONS.md D-001 to D-011; LEARNING-LOG.md; empty docs/adr and docs/concepts; CLAUDE.md approved (with PR-only workflow); .claude/settings.json and scripts/hooks/block-applied-migration.ps1 approved and written.
Checks: no application code yet, so no build. tasks.json parses (36 tasks, all depends_on valid). Migration hook tested on a dummy file: untracked exit 0, tracked exit 2, non-migration exit 0; dummy removed.
Environment: Java 24.0.2 (needs JDK 25), Docker 28.0.4 installed but daemon not running, Node 22.14.0, npm 11.4.2, git 2.48.1, no global Maven (wrapper). Skills present: frontend-design, emil-design-eng, design-taste-frontend, context7-mcp, design:accessibility-review. Missing: pick-ui-library. context7 MCP needs /mcp sign-in.
Decisions: D-001 to D-011.
Learning: none yet.
Half-done: first commit not made (bootstrap commit goes straight to main per D-010; every later change via PR).
Next: M0.1 on a branch (feat/M0.1-backend-skeleton). Before M0.1: install JDK 25, start Docker Desktop.
Open questions for Anson: say "commit" (and "push" for the bootstrap commit to main).
