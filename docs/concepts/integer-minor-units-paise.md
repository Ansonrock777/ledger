# Integer minor units (paise)

_Draft by Claude, to be rewritten by Anson._

We count money in whole paise, like counting whole coins, so nothing gets lost in tiny decimals.

**Example:** User 1's ₹10.50 is stored as 1050 paise.

- Where in this repo: BIGINT columns, `long` in Java, `amountPaise` in JSON, `formatPaise`
- Proved by: PaiseNotDoubleTest, money.spec.ts, ADR-0002
