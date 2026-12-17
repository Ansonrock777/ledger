# Hash map / set

_Draft by Claude, to be rewritten by Anson._

## In simple words

Coat hooks with numbers. You know the hook, so you go straight to your coat.

**Example:** User 1's payment "INV-1023" is found at once, without looking through user 2's and user 3's.

## Idea

A **hash map** stores key → value. It turns the key into a number (the hash) that says which slot to look in, so finding a key takes about the same time with 10 items or 10 million. A **hash set** is the same with keys only: it answers "have I seen this?".

Trade-offs: it uses extra memory, it keeps no order (use `TreeMap` for order), and it lives only in the program's memory.

In Java, a `record` works as a key because two records with the same field values are equal and hash the same.

## In this project

All in `reconciliation/engine/Reconciler.java`:

| Where | Key | Value | Why |
| --- | --- | --- | --- |
| `exact()` | `Key(reference, amount)` | queue of book entries | find a line's partner in one lookup |
| `duplicates()` | `LineKey(reference, amount, date)` (a set) | none | spot a second copy of a matched line |
| `amountDate()` | line id; entry id | candidates; times chosen | match only if unique on both sides |
| `fuzzyReference()` | amount | entries with that amount | compare typos only within one amount |
| `leftovers()` | reference | queue of entries | find same reference, wrong amount |
| `History.rejected` | `Pair(lineId, entryId)` (a set) | none | never propose a pair a person rejected |

### EXACT, step by step

1. Put every entry into the map under (normalized reference, amount). Entries with no reference are skipped.
2. For each bank line, look up its (reference, amount) once.
3. If found, take the first entry from the queue and record the match.

The value is a queue because two entries can share a key. They are paired one each, in id order, and extras go on to later steps.

Without the map, every line would be compared with every entry: 10,000 × 10,000 = 100 million checks instead of about 20,000 steps.

## Why idempotency is NOT a hash map

A map is empty after a restart, and two copies of the app would each have their own. A retry could then pay twice. So the key is kept in Postgres, under a unique index.

## If you want to change it

- **Match on one more field** (for example currency): add it to the `Key` record and both places that build it.
- **Looser matching** (near amounts, near dates): a hash map only finds exact keys, so use sorting or a `TreeMap`.

Proved by: `ExactMatchTest`
