-- V8 (M5.2): reconciliation results. Runs are append-only. Matches, their entries and breaks may
-- change in exactly one way each (a human decision), enforced by column grants AND triggers:
--   matches:       SUGGESTED -> CONFIRMED | REJECTED   (status, decided_by, decided_at)
--   match_entries: released false -> true              (set by a trigger when the match is rejected)
--   breaks:        OPEN -> EXPLAINED                   (status, note, explained_by, explained_at)
-- Nothing is ever deleted.

CREATE TABLE reconciliation_runs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    statement_id BIGINT      NOT NULL REFERENCES statements (id),
    started_by   BIGINT      NOT NULL REFERENCES users (id),
    started_at   TIMESTAMPTZ NOT NULL,
    finished_at  TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    matched      INT         NOT NULL CHECK (matched >= 0),    -- new CONFIRMED matches in this run
    suggested    INT         NOT NULL CHECK (suggested >= 0),  -- new SUGGESTED matches
    breaks       INT         NOT NULL CHECK (breaks >= 0)      -- new breaks
);

CREATE TABLE matches (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id            BIGINT      NOT NULL REFERENCES reconciliation_runs (id),
    statement_line_id BIGINT      NOT NULL REFERENCES statement_lines (id),
    rule              TEXT        NOT NULL CHECK (rule IN ('EXACT', 'AMOUNT_DATE', 'FUZZY_REF', 'GROUP')),
    status            TEXT        NOT NULL CHECK (status IN ('CONFIRMED', 'SUGGESTED', 'REJECTED')),
    decided_by        BIGINT REFERENCES users (id),
    decided_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    -- Only fuzzy matches are suggestions; every other rule is sure enough to confirm by itself.
    CONSTRAINT matches_only_fuzzy_is_suggested CHECK (rule = 'FUZZY_REF' OR status = 'CONFIRMED'),
    CONSTRAINT matches_decision_complete CHECK ((decided_by IS NULL) = (decided_at IS NULL)),
    -- A suggestion is undecided; a decided suggestion names who decided (no "REJECTED by nobody").
    CONSTRAINT matches_suggestion_decided_by_someone CHECK (CASE
        WHEN status = 'SUGGESTED' THEN decided_by IS NULL
        WHEN rule = 'FUZZY_REF' THEN decided_by IS NOT NULL
        ELSE true END)
);
-- A bank line is in at most one live (not rejected) match.
CREATE UNIQUE INDEX matches_one_live_per_line ON matches (statement_line_id) WHERE status <> 'REJECTED';

CREATE TABLE match_entries (
    match_id BIGINT  NOT NULL REFERENCES matches (id),
    entry_id BIGINT  NOT NULL REFERENCES entries (id),
    released BOOLEAN NOT NULL DEFAULT false,  -- true once the match is rejected: the entry is free again
    PRIMARY KEY (match_id, entry_id)
);
-- A ledger entry is in at most one live match.
CREATE UNIQUE INDEX match_entries_one_live_per_entry ON match_entries (entry_id) WHERE NOT released;

CREATE TABLE breaks (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id            BIGINT      NOT NULL REFERENCES reconciliation_runs (id),
    type              TEXT        NOT NULL CHECK (type IN ('MISSING_IN_LEDGER', 'MISSING_AT_BANK',
                                                           'AMOUNT_MISMATCH', 'DUPLICATE_BANK_LINE',
                                                           'AMBIGUOUS_GROUP')),
    statement_line_id BIGINT REFERENCES statement_lines (id),
    entry_id          BIGINT REFERENCES entries (id),
    status            TEXT        NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'EXPLAINED')),
    note              TEXT CHECK (note IS NULL OR length(note) BETWEEN 1 AND 1000),
    explained_by      BIGINT REFERENCES users (id),
    explained_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    -- Which side(s) each type points at.
    CONSTRAINT breaks_sides CHECK (CASE type
        WHEN 'MISSING_AT_BANK' THEN statement_line_id IS NULL AND entry_id IS NOT NULL
        WHEN 'AMOUNT_MISMATCH' THEN statement_line_id IS NOT NULL AND entry_id IS NOT NULL
        ELSE statement_line_id IS NOT NULL AND entry_id IS NULL END),
    CONSTRAINT breaks_explanation_complete CHECK ((status = 'EXPLAINED')
        = (note IS NOT NULL AND explained_by IS NOT NULL AND explained_at IS NOT NULL))
);
-- Re-running a reconciliation never raises the same break twice (INSERT ... ON CONFLICT DO NOTHING).
CREATE UNIQUE INDEX breaks_once ON breaks (type, coalesce(statement_line_id, 0), coalesce(entry_id, 0));
CREATE INDEX breaks_status_type_idx ON breaks (status, type);

-- Runs: append-only like the ledger.
CREATE TRIGGER reconciliation_runs_append_only
    BEFORE UPDATE OR DELETE ON reconciliation_runs
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER reconciliation_runs_no_truncate
    BEFORE TRUNCATE ON reconciliation_runs
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();

-- The one allowed change per table, checked for every role (the grants below only cover ledger_app).
-- One function per table: PL/pgSQL does not short-circuit, so OLD.released would fail on matches.
CREATE FUNCTION matches_one_way() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF NOT (OLD.status = 'SUGGESTED' AND NEW.status IN ('CONFIRMED', 'REJECTED')
            AND NEW.decided_by IS NOT NULL AND NEW.decided_at IS NOT NULL
            AND NEW.run_id = OLD.run_id AND NEW.statement_line_id = OLD.statement_line_id
            AND NEW.rule = OLD.rule AND NEW.created_at = OLD.created_at) THEN
        RAISE EXCEPTION 'match % can only go from SUGGESTED to CONFIRMED or REJECTED, once, by a named user (decided_by, decided_at)', OLD.id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE FUNCTION match_entries_one_way() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF NOT (NOT OLD.released AND NEW.released
            AND NEW.match_id = OLD.match_id AND NEW.entry_id = OLD.entry_id
            AND EXISTS (SELECT 1 FROM matches WHERE id = NEW.match_id AND status = 'REJECTED')) THEN
        RAISE EXCEPTION 'a match entry can only be released, once, after its match was rejected'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE FUNCTION breaks_one_way() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF NOT (OLD.status = 'OPEN' AND NEW.status = 'EXPLAINED'
            AND NEW.run_id = OLD.run_id AND NEW.type = OLD.type
            AND NEW.statement_line_id IS NOT DISTINCT FROM OLD.statement_line_id
            AND NEW.entry_id IS NOT DISTINCT FROM OLD.entry_id AND NEW.created_at = OLD.created_at) THEN
        RAISE EXCEPTION 'break % can only go from OPEN to EXPLAINED, once', OLD.id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER matches_one_way BEFORE UPDATE ON matches
    FOR EACH ROW EXECUTE FUNCTION matches_one_way();
CREATE TRIGGER match_entries_one_way BEFORE UPDATE ON match_entries
    FOR EACH ROW EXECUTE FUNCTION match_entries_one_way();
CREATE TRIGGER breaks_one_way BEFORE UPDATE ON breaks
    FOR EACH ROW EXECUTE FUNCTION breaks_one_way();

CREATE TRIGGER matches_no_delete BEFORE DELETE ON matches
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER match_entries_no_delete BEFORE DELETE ON match_entries
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER breaks_no_delete BEFORE DELETE ON breaks
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER matches_no_truncate BEFORE TRUNCATE ON matches
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER match_entries_no_truncate BEFORE TRUNCATE ON match_entries
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();
CREATE TRIGGER breaks_no_truncate BEFORE TRUNCATE ON breaks
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_forbid_change();

-- New rows start at the beginning of their one-way path: a match entry is never inserted already
-- released (that would let one entry sit in two live matches), a break never already explained.
CREATE FUNCTION reconciliation_insert_fresh() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'new % rows must start % (released = false / status = OPEN)', TG_TABLE_NAME, 'fresh'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER match_entries_insert_fresh BEFORE INSERT ON match_entries
    FOR EACH ROW WHEN (NEW.released) EXECUTE FUNCTION reconciliation_insert_fresh();
CREATE TRIGGER breaks_insert_fresh BEFORE INSERT ON breaks
    FOR EACH ROW WHEN (NEW.status <> 'OPEN') EXECUTE FUNCTION reconciliation_insert_fresh();

-- Rejecting a suggestion frees its entries in the same statement, so the two can never disagree.
CREATE FUNCTION release_rejected_match_entries() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    UPDATE match_entries SET released = true WHERE match_id = NEW.id AND NOT released;
    RETURN NULL;
END;
$$;

CREATE TRIGGER matches_release_on_reject AFTER UPDATE OF status ON matches
    FOR EACH ROW WHEN (NEW.status = 'REJECTED')
    EXECUTE FUNCTION release_rejected_match_entries();

GRANT UPDATE (status, decided_by, decided_at) ON matches TO ledger_app;
GRANT UPDATE (released) ON match_entries TO ledger_app;
GRANT UPDATE (status, note, explained_by, explained_at) ON breaks TO ledger_app;
