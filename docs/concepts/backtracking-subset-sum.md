# Backtracking / subset sum

_Draft by Claude, to be rewritten by Anson._

Try each candidate in or out, and abandon a branch as soon as it cannot reach the target. Exponential in the worst case, fine with hard caps (20 candidates, groups of 5), and stopping at 2 solutions tells 'one' from 'ambiguous'.

- Where in this repo: `SubsetSum.find`
- Proved by: SubsetSumTest (vs brute force)
