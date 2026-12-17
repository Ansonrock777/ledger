# Cached vs derived balance

_Draft by Claude, to be rewritten by Anson._

We keep the total written down so we don't count again every time, and we check it now and then.

**Example:** User 1's page shows ₹500 at once. At night the app adds up all their lines to check it is still ₹500.

- Where in this repo: `accounts.balance`, `BalanceIntegrityJob`
- Proved by: IntegrityTest, T7, ADR-0003
