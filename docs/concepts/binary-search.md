# Binary search

_Draft by Claude, to be rewritten by Anson._

On a sorted list, halve the search range each step: O(log n). Searching for the first entry after t (the upper bound) and taking the one before it gives the as-of balance, the last one winning on ties.

- Where in this repo: `AsOfBalance.binarySearch`
- Proved by: AsOfBalanceTest, HistoryApiTest property
