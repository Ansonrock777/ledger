# Concurrency testing (ExecutorService, CountDownLatch/CyclicBarrier)

_Draft by Claude, to be rewritten by Anson._

To provoke races, many threads must hit the code at the same moment. Each thread waits at a latch; releasing it starts them together, so they really overlap.

- Where in this repo: `support/Race`
- Proved by: ConcurrencyTest, ReversalTest races, T7 concurrent
