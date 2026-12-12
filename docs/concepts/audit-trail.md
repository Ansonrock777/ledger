# Audit trail

_Draft by Claude, to be rewritten by Anson._

Staff postings (deposit, withdrawal, reversal), reconciliation runs and decisions on matches and breaks write a row saying who did what to which record, in the same transaction as the action, so the two always agree.

- Where in this repo: `audit_log`, `AuditLog.record` (MANDATORY)
- Proved by: DepositWithdrawalTest, ReviewApiTest
