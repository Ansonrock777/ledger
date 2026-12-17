# Deadlocks and lock ordering

_Draft by Claude, to be rewritten by Anson._

If two people each hold what the other wants, both wait forever. So everyone picks things up in the same order.

**Example:** User 1 pays user 2 while user 2 pays user 1. Both payments lock the lower account number first, so one simply waits.

- Where in this repo: `ORDER BY id FOR UPDATE`
- Proved by: T3 (shown red first: 75 deadlocks in 120 transfers)
