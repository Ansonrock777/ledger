# Big-O

_Draft by Claude, to be rewritten by Anson._

## In simple words

How much more work is there when there are more things?

**Example:** With 10 payments, matching takes a little work. With twice as many, the hash map step does twice the work, but trying every handful does far more than twice.

## Idea

Big-O describes how the work grows as the input grows, not how many milliseconds it takes.

| Big-O | Double the input and the work... | Example |
| --- | --- | --- |
| O(1) | stays the same | one hash map lookup |
| O(n) | doubles | one pass over a list |
| O(n log n) | a bit more than doubles | sorting |
| O(n²) | grows 4 times | comparing every item with every item |
| O(2ⁿ) | is squared | trying every combination |

## In this project

All of it is in `reconciliation/engine/Reconciler.java`. `n` = bank lines, `m` = book entries. The steps run in this order, and each sees only what the earlier ones left.

| Step | Method | How | Cost |
| --- | --- | --- | --- |
| 1. EXACT | `exact()` | hash map keyed by (reference, amount) | about O(n + m) |
| then duplicates | `duplicates()` | hash set of (reference, amount, date) | about O(n) |
| 2. AMOUNT_DATE | `amountDate()` | sort both, then two pointers | O(n log n + m log m), plus the entries inside each date window |
| 3. FUZZY_REF | `fuzzyReference()` | edit distance, only between equal amounts | O(k²) if `k` lines and `k` entries share one amount |
| 4. GROUP | `group()` + `SubsetSum` | backtracking | exponential, so capped |
| 5. leftovers | `leftovers()` | hash map by reference | about O(n + m) |

GROUP also filters all remaining entries (and sorts the ones that qualify) once for every remaining line, so that part is at most about O(n × m log m).

## The caps

`Settings.DEFAULTS` in `engine/Settings.java`:

| Setting | Value | Meaning |
| --- | --- | --- |
| `dateWindowDays` | 3 | how far apart bank date and booking date may be |
| `maxEditDistance` | 2 | how many typos a reference may have |
| `maxGroupCandidates` | 20 | entries considered for one group |
| `maxGroupSize` | 5 | entries in one group |
| `lookaroundDays` | 7 | how far around the statement entries are loaded |

With 20 candidates and groups of 2 to 5 there are at most 21,679 combinations per line. `SubsetSum` cuts this further: it tries large amounts first, stops a branch that cannot reach the target, and stops after two solutions.

If more than 20 entries qualify, only the 20 closest in date are searched. A single group found then is reported as AMBIGUOUS_GROUP, because another could be hiding in the rest.

## If you want to change it

- **Bigger groups or more candidates:** change `Settings.DEFAULTS`. Combinations grow fast (40 candidates, groups up to 5: about 760,000).
- **Still too slow after that:** meet-in-the-middle (split the candidates in half, list each half's sums, match them with a hash map). More memory, less searching.
- **Many lines left at step 4:** group entries by date once, instead of filtering all of them for every line.
- **Measure first.** The engine has not been timed on its own.

Proved by: `SubsetSumTest.capsAreRespected`
