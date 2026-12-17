# 1D and 2D dynamic programming (edit distance)

_Draft by Claude, to be rewritten by Anson._

A typo is a small spelling mistake. We count how many letters you must fix to turn one word into the other.

**Example:** User 1's payment is "INV-1023" in our book, but the bank wrote "INV-1032". Two characters are wrong, so the count is 2. If the amount is the same, the app asks a person "are these the same?". To count, it fills a small table one box at a time, using the boxes next to it.

- Where in this repo: `EditDistance.table/rolling`
- Proved by: EditDistanceTest
