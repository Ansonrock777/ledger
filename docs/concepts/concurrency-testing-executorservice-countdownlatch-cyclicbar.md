# Concurrency testing (ExecutorService, CountDownLatch/CyclicBarrier)

_Draft by Claude, to be rewritten by Anson._

To test crowding, make many people rush in at exactly the same moment.

**Example:** Pretend 50 payments to user 2 wait behind a gate. Open the gate, then check user 2's total is right.

- Where in this repo: `support/Race`
- Proved by: ConcurrencyTest, ReversalTest races, T7 concurrent
