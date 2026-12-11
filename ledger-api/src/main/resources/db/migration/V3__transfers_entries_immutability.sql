-- V3 (M1.2): transfers and entries, append-only.
-- Defence in depth: ledger_app has no UPDATE/DELETE/TRUNCATE on these tables (default privileges),
-- and triggers refuse those operations for every role, even a superuser.

CREATE TABLE transfers (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind                 TEXT        NOT NULL CHECK (kind IN ('TRANSFER', 'DEPOSIT', 'WITHDRAWAL', 'REVERSAL')),
    initiated_by         BIGINT      NOT NULL REFERENCES users (id),
    idempotency_key      TEXT        NOT NULL CHECK (length(idempotency_key) BETWEEN 1 AND 255),
    request_hash         TEXT        NOT NULL CHECK (request_hash ~ '^[0-9a-f]{64}$'),  -- SHA-256 hex
    bank_reference       TEXT CHECK (bank_reference IS NULL OR length(bank_reference) BETWEEN 1 AND 140),
    memo                 TEXT CHECK (memo IS NULL OR length(memo) <= 140),
    reverses_transfer_id BIGINT REFERENCES transfers (id),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    -- Idempotency: one key per user, enforced by the database (never a Java map).
    CONSTRAINT transfers_idempotency UNIQUE (initiated_by, idempotency_key),
    -- A transfer is reversed at most once (several NULLs are allowed in a unique index).
    CONSTRAINT transfers_reverse_once UNIQUE (reverses_transfer_id),
    CONSTRAINT transfers_bank_reference_required
        CHECK (kind NOT IN ('DEPOSIT', 'WITHDRAWAL') OR bank_reference IS NOT NULL),
    CONSTRAINT transfers_reversal_link CHECK ((kind = 'REVERSAL') = (reverses_transfer_id IS NOT NULL))
);

CREATE INDEX transfers_bank_reference_idx ON transfers (bank_reference);

CREATE TABLE entries (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transfer_id   BIGINT      NOT NULL REFERENCES transfers (id),
    account_id    BIGINT      NOT NULL REFERENCES accounts (id),
    amount        BIGINT      NOT NULL CHECK (amount <> 0),   -- signed paise: minus = money out
    balance_after BIGINT      NOT NULL,                       -- account balance right after this entry
    seq           BIGINT      NOT NULL CHECK (seq > 0),       -- per-account entry number: 1, 2, 3, ...
    created_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT entries_account_seq UNIQUE (account_id, seq),
    CONSTRAINT entries_one_per_account UNIQUE (transfer_id, account_id)
);

-- As-of balance lookups: last entry of an account at or before a time (M4.4).
CREATE INDEX entries_account_created_idx ON entries (account_id, created_at);

CREATE FUNCTION ledger_forbid_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION '% on % is not allowed: ledger history is append-only (reverse it instead)',
        TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER transfers_append_only
    BEFORE UPDATE OR DELETE ON transfers
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER transfers_no_truncate
    BEFORE TRUNCATE ON transfers
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();

CREATE TRIGGER entries_append_only
    BEFORE UPDATE OR DELETE ON entries
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER entries_no_truncate
    BEFORE TRUNCATE ON entries
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();
