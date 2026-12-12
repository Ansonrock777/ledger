# Deadlocks and lock ordering

_Draft by Claude, to be rewritten by Anson._

If A locks row 1 then waits for row 2 while B holds row 2 and waits for row 1, neither can continue: a deadlock. Locking rows in one global order (smallest id first) makes such a cycle impossible.

- Where in this repo: `ORDER BY id FOR UPDATE`
- Proved by: T3 (shown red first: 75 deadlocks in 120 transfers)
