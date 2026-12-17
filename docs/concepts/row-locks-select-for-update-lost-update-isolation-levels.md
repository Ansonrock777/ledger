# Row locks, SELECT ... FOR UPDATE, lost update, isolation levels

_Draft by Claude, to be rewritten by Anson._

Only one person can change an account at a time. The others wait their turn.

**Example:** User 1 and user 3 both pay user 2 at once. User 3's payment waits, then adds to user 2's new balance.

- Where in this repo: `TransferRepository.readAccounts`
- Proved by: T2, ADR-0001
