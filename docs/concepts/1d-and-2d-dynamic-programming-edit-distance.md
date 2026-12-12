# 1D and 2D dynamic programming (edit distance)

_Draft by Claude, to be rewritten by Anson._

Edit distance fills a table where each cell is the cheapest way to turn one prefix into another, built from its three neighbours. Each row needs only the row above, so two rows are enough.

- Where in this repo: `EditDistance.table/rolling`
- Proved by: EditDistanceTest
