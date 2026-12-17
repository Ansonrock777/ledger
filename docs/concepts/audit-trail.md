# Audit trail

_Draft by Claude, to be rewritten by Anson._

When a worker does something important, we write down who did it.

**Example:** A staff member undoes user 1's payment to user 2. The book says which staff member did it and when.

- Where in this repo: `audit_log`, `AuditLog.record` (MANDATORY)
- Proved by: DepositWithdrawalTest, ReviewApiTest
