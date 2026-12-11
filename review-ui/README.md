# review-ui

The break-review console for the Ledger API (Next.js 16, TypeScript strict, Tailwind 4).
Design brief: `../.claude/rules/frontend.md`; decisions: `../docs/DECISIONS.md` (D-044).

| Command | What it does |
|---|---|
| `npm run dev` | Dev server on http://localhost:3000 (API expected on http://localhost:8080, override with `NEXT_PUBLIC_API_URL`) |
| `npm run lint` / `npm run typecheck` / `npm run build` | The checks |
| `npm run gen:api` | Regenerate `src/api/schema.d.ts` from `openapi.json` |
| `npm run test:unit` | Plain TypeScript tests (Playwright runner, no browser) |
| `npm run test:e2e` | Browser test against a running API and UI (M8.4) |

`openapi.json` is a snapshot of the API's `/v3/api-docs`. The backend test `OpenApiSnapshotTest`
fails if it drifts; after an API change run it once with `-Dopenapi.write=true`, then `npm run gen:api`.

Credentials are kept in memory only: reloading the page signs you out.
