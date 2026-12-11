-- V5 (M1.2): bank statements, append-only like the ledger. The upload endpoint arrives in M5.1;
-- the tables are created now so their immutability is in place from the start (D-027).

CREATE TABLE statements (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    filename    TEXT        NOT NULL CHECK (length(filename) BETWEEN 1 AND 255),
    file_sha256 TEXT        NOT NULL UNIQUE CHECK (file_sha256 ~ '^[0-9a-f]{64}$'),  -- same file twice is refused
    uploaded_by BIGINT      NOT NULL REFERENCES users (id),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE statement_lines (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    statement_id BIGINT NOT NULL REFERENCES statements (id),
    bank_line_id TEXT   NOT NULL UNIQUE CHECK (length(bank_line_id) BETWEEN 1 AND 64),  -- the bank's own id
    value_date   DATE   NOT NULL,
    amount       BIGINT NOT NULL CHECK (amount <> 0),  -- bank view: plus = money in, minus = money out
    reference    TEXT   NOT NULL CHECK (length(reference) <= 140),
    description  TEXT   CHECK (description IS NULL OR length(description) <= 500)
);

CREATE INDEX statement_lines_statement_idx ON statement_lines (statement_id);

CREATE TRIGGER statements_append_only
    BEFORE UPDATE OR DELETE ON statements
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER statements_no_truncate
    BEFORE TRUNCATE ON statements
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();

CREATE TRIGGER statement_lines_append_only
    BEFORE UPDATE OR DELETE ON statement_lines
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER statement_lines_no_truncate
    BEFORE TRUNCATE ON statement_lines
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();
