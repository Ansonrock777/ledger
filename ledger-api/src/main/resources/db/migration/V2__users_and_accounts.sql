-- V2 (M1.1): users and accounts. Money is BIGINT paise everywhere (never float or numeric).

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      TEXT        NOT NULL UNIQUE CHECK (length(username) BETWEEN 1 AND 64),
    password_hash TEXT        NOT NULL,                       -- BCrypt, never the password
    role          TEXT        NOT NULL CHECK (role IN ('USER', 'STAFF')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE accounts (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_user_id BIGINT REFERENCES users (id),               -- NULL only for OUTSIDE
    type          TEXT        NOT NULL CHECK (type IN ('USER', 'OUTSIDE')),
    balance       BIGINT      NOT NULL DEFAULT 0,             -- cached; equals the sum of its entries
    entry_seq     BIGINT      NOT NULL DEFAULT 0,             -- last entry number used for this account
    created_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    -- Only the OUTSIDE account (money entering/leaving the app) may go below zero.
    CONSTRAINT accounts_balance_non_negative CHECK (type = 'OUTSIDE' OR balance >= 0),
    CONSTRAINT accounts_owner_matches_type CHECK ((type = 'OUTSIDE') = (owner_user_id IS NULL)),
    CONSTRAINT accounts_entry_seq_non_negative CHECK (entry_seq >= 0)
);

-- Exactly one OUTSIDE account: a unique index over a constant, limited to OUTSIDE rows.
CREATE UNIQUE INDEX accounts_single_outside ON accounts ((true)) WHERE type = 'OUTSIDE';
CREATE INDEX accounts_owner_idx ON accounts (owner_user_id);

-- The app may change only the cached balance and the entry counter (column-level grant).
-- Default privileges already give SELECT and INSERT; DELETE and TRUNCATE are never granted.
GRANT UPDATE (balance, entry_seq) ON accounts TO ledger_app;

INSERT INTO accounts (type) VALUES ('OUTSIDE');
