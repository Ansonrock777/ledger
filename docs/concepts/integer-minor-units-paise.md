# Integer minor units (paise)

_Draft by Claude, to be rewritten by Anson._

Money is a whole number of paise in a 64-bit integer. Floating point cannot hold 0.1 exactly, so sums drift; integers add exactly. Rupees appear only when the UI formats a number for people.

- Where in this repo: BIGINT columns, `long` in Java, `amountPaise` in JSON, `formatPaise`
- Proved by: PaiseNotDoubleTest, money.spec.ts, ADR-0002
