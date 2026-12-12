# End-to-end test (M8.4)

`review.spec.ts` signs in, opens a break with the keyboard, explains it, and runs an axe
(WCAG 2.2 AA) check on every page, in dark and light themes.

It needs a running API with known data and the UI:

```powershell
cd ledger-api; .\mvnw.cmd verify; cd ..   # builds the jar
.\scripts\review-stack.ps1                # throwaway Postgres (port 5434) + API (8080) + demo data
cd review-ui; npm run dev                 # UI on http://localhost:3000 (another terminal)
npx playwright test --project=e2e
..\scripts\review-stack.ps1 -Down         # stop and remove the throwaway database
```

The test uses the installed Google Chrome (`channel: chrome`, no browser download). Each run
explains one open break; a fresh stack has 8, so restart the stack after 8 runs.
