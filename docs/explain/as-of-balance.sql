-- M4.4: capture the plans of the as-of balance and history queries on a realistic amount of data.
-- Runs inside one transaction that is ROLLED BACK: nothing is left in the database.
-- Run (from the repo root, dev DB up):
--   docker exec -i ledger-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < docs/explain/as-of-balance.sql
BEGIN;
SET LOCAL session_replication_role = replica;  -- skip the zero-sum and same-transaction triggers for bulk data (owner only)

INSERT INTO users (username, password_hash, role) VALUES ('explain-user', 'x', 'USER');
INSERT INTO accounts (owner_user_id, type)
SELECT (SELECT id FROM users WHERE username = 'explain-user'), 'USER' FROM generate_series(1, 1000);

-- 1,000 accounts x 200 entries = 200,000 entries, one transfer each, one second apart per account.
CREATE TEMP TABLE acc AS
SELECT id, row_number() OVER (ORDER BY id) AS n FROM accounts
WHERE owner_user_id = (SELECT id FROM users WHERE username = 'explain-user');

INSERT INTO transfers (kind, initiated_by, idempotency_key, request_hash)
SELECT 'TRANSFER', (SELECT id FROM users WHERE username = 'explain-user'), 'explain-' || g, repeat('0', 64)
FROM generate_series(1, 200000) g;

INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq, created_at)
SELECT t.id, a.id, 100, 100 * s, s, TIMESTAMPTZ '2026-01-01 00:00:00+00' + s * INTERVAL '1 second'
FROM generate_series(1, 200000) g
JOIN acc a ON a.n = ((g - 1) % 1000) + 1
CROSS JOIN LATERAL (SELECT ((g - 1) / 1000) + 1 AS s) seqs
JOIN transfers t ON t.idempotency_key = 'explain-' || g;

ANALYZE entries;
ANALYZE transfers;

\echo '=== As-of balance (AccountRepository.balanceAt) ==='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF)
SELECT balance_after FROM entries
WHERE account_id = (SELECT id FROM acc WHERE n = 500) AND created_at <= TIMESTAMPTZ '2026-01-01 00:01:40+00'
ORDER BY created_at DESC, seq DESC
LIMIT 1;

\echo '=== History page (AccountRepository.entries, keyset) ==='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF)
SELECT e.seq, e.transfer_id, t.kind, e.amount, e.balance_after, e.created_at
FROM entries e JOIN transfers t ON t.id = e.transfer_id
WHERE e.account_id = (SELECT id FROM acc WHERE n = 500) AND e.seq > 150
ORDER BY e.seq
LIMIT 51;

\echo '=== For contrast: OFFSET paging reads and throws away the skipped rows ==='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF)
SELECT e.seq FROM entries e
WHERE e.account_id = (SELECT id FROM acc WHERE n = 500)
ORDER BY e.seq
OFFSET 150 LIMIT 51;

ROLLBACK;
