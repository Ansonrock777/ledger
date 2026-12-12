# As-of balance and B-tree indexes

_Draft by Claude, to be rewritten by Anson._

The balance at a past moment is the balance after the last entry at or before it. A B-tree index on (account_id, created_at) lets Postgres jump straight to that entry and read one or two rows instead of scanning the history.

- Where in this repo: `AccountRepository.balanceAt`, `entries_account_created_idx`
- Proved by: HistoryApiTest, docs/explain/as-of-balance.txt
