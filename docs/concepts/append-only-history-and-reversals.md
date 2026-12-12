# Append-only history and reversals

_Draft by Claude, to be rewritten by Anson._

Ledger rows are never edited or deleted. A mistake is fixed by a new, opposite movement (a reversal), so the books show what happened and when, and old balances stay true. Triggers refuse UPDATE, DELETE and TRUNCATE for every role, and the app's role has no such rights.

- Where in this repo: V3 triggers, `POST /transfers/{id}/reverse`
- Proved by: ImmutabilityTest (T5), ReversalTest
