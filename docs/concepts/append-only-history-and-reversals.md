# Append-only history and reversals

_Draft by Claude, to be rewritten by Anson._

We never rub anything out. If we made a mistake, we write a new line that undoes it.

**Example:** User 1 paid user 2 ₹100 by mistake. We keep that line and add "User 2 gives ₹100 back".

- Where in this repo: V3 triggers, `POST /transfers/{id}/reverse`
- Proved by: ImmutabilityTest (T5), ReversalTest
