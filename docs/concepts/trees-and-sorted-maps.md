# Trees and sorted maps

_Draft by Claude, to be rewritten by Anson._

A sorted map (a red-black tree in Java's TreeMap) keeps keys in order, so 'greatest key at or before t' (floorEntry) is fast. It is the in-memory model of the database's B-tree.

- Where in this repo: `AsOfBalance.index/floor`
- Proved by: AsOfBalanceTest
