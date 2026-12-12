# Hot account contention

_Draft by Claude, to be rewritten by Anson._

When every request must lock the same row, they queue behind each other. Every deposit and withdrawal locks the OUTSIDE row, which shows as worse tail latency, not lower throughput, in the benchmark.

- Where in this repo: OUTSIDE account; bench/
- Proved by: bench/README.md (hot vs spread)
