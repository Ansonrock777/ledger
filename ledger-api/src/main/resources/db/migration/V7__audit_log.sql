-- V7 (M4.2): audit trail. One row per staff action, written in the SAME transaction as the
-- action, so a rolled-back action leaves no audit row and a committed one always has its row.
-- Append-only like the ledger: ledger_app gets SELECT and INSERT only (default privileges),
-- and the triggers refuse UPDATE, DELETE and TRUNCATE for every role.

CREATE TABLE audit_log (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_user_id BIGINT      NOT NULL REFERENCES users (id),
    action        TEXT        NOT NULL CHECK (length(action) BETWEEN 1 AND 64),
    entity        TEXT        NOT NULL CHECK (length(entity) BETWEEN 1 AND 64),
    entity_id     BIGINT      NOT NULL,
    detail        JSONB       NOT NULL DEFAULT '{}'::jsonb,
    at            TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX audit_log_entity_idx ON audit_log (entity, entity_id);

CREATE TRIGGER audit_log_append_only
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER audit_log_no_truncate
    BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();
