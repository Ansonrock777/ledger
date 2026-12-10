---
paths:
  - "review-ui/**"
---

# Frontend rules (review-ui) — design brief from BUILD-PROMPT section 8.1

- **Who uses it:** a staff member clearing reconciliation breaks, many in a row. Speed and clarity beat decoration.
- **Feel:** quiet, dense, readable operations console. Neutral background, one accent colour, colour only for meaning (open, explained, suggested, error). Light and dark mode.
- **Numbers:** rupees via `Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })`, converted from paise in one tested helper. Right-aligned, `font-variant-numeric: tabular-nums`. References, IDs and amounts in monospace.
- **Screens:** login; breaks list (status/type filters, counts per type, table sorted by date); break detail (statement line side by side with candidate entries, differences highlighted, explain form with required note, confirm/reject for suggestions).
- **States:** every screen has loading (skeleton), empty ("No open breaks") and error with retry. Toast on action success/failure.
- **Keyboard:** `j`/`k` move, `Enter` open, `e` focus explain box, `Esc` back. Visible focus rings.
- **Accessibility:** WCAG 2.2 AA contrast, real labels, real `<button>`s, status never by colour alone. axe check in Playwright must pass.
- **Security:** Basic credentials in memory only (never `localStorage` or a readable cookie). Render notes and references as text, never HTML.
- **Motion:** plain CSS transitions only. No animation library.
- **Libraries:** only those in BUILD-PROMPT sections 7.2 and 8.2. Ask before adding others.
- Next.js 16: `middleware.ts` is now `proxy.ts`; caching defaults changed. Check docs before routing/data code.
- Checks: `npm run lint`, `npm run typecheck`, `npm run build`, Playwright test.
