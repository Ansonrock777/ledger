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

## Second job: end-to-end with axe (M8.4)

Runs `review.spec.ts` against a real API and database on the runner. Also needs Anson's yes.

```yaml
  e2e:
    name: End-to-end (Playwright + axe)
    runs-on: ubuntu-latest
    needs: [frontend]
    services:
      postgres:
        image: postgres:18
        env:
          POSTGRES_USER: ledger_owner
          POSTGRES_PASSWORD: e2e-owner-pw
          POSTGRES_DB: ledger
          LEDGER_APP_PASSWORD: e2e-app-pw
        ports: ["5434:5432"]
        # db/init/01-roles.sh must run: mount it with a docker run step instead of a service
        # if the runner cannot mount files into services.
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 25, cache: maven }
      - uses: actions/setup-node@v4
        with: { node-version: 22, cache: npm, cache-dependency-path: review-ui/package-lock.json }
      - run: cd ledger-api && ./mvnw -q package -DskipTests   # tests already ran in the backend job
      - run: ./scripts/review-stack.sh                         # bash twin of review-stack.ps1 (to write)
      - run: cd review-ui && npm ci && npx playwright install --with-deps chromium
      - run: cd review-ui && npm run build && (npm start &) && npx wait-on http://localhost:3000
      - run: cd review-ui && PW_CHANNEL=chromium npx playwright test --project=e2e
```

Open points before accepting: a bash version of the stack script, and whether to download the
Playwright browser in CI (it is a download from Microsoft's CDN).
