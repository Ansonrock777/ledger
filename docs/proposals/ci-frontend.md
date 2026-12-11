# Proposal: frontend jobs in CI (M8.1) — needs Anson's yes

BUILD-PROMPT 7.3 says later CI changes need Anson's approval, so this is written down instead of
applied. To accept: add the job below to `.github/workflows/ci.yml` (or ask Claude to), then mark
M8.1 `passes: true` in `docs/tasks.json`.

```yaml
  frontend:
    name: Frontend (lint, types, build, unit)
    runs-on: ubuntu-latest
    defaults:
      run:
        working-directory: review-ui
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 22
          cache: npm
          cache-dependency-path: review-ui/package-lock.json
      - run: npm ci
      - run: npm run lint
      - run: npm run typecheck
      - run: npm run build
      - run: npx playwright test --project=unit
```

The end-to-end test (M8.4) needs the API and a database; a second job for it is proposed with M8.4.
