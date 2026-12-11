-- V6 (M1 review): entries may only be added in the same transaction that created their transfer.
--
-- Hole closed: the zero-sum check (V4) only asks "do this transfer's entries sum to 0 with >= 2
-- rows?". A LATER transaction could add a balanced pair (+X on C, -X on D) to an old, committed
-- transfer: still 0, still >= 2 rows, so nothing refused it, and the meaning of a past transfer
-- would change without touching any old row (for example an old TRANSFER gaining an OUTSIDE leg,
-- a deposit with no bank reference).
--
-- How: xmin is the id of the transaction that inserted a row. If the transfer row's xmin is not
-- the current transaction, the transfer was created by someone else, earlier.
-- Consequence: the transfer row must not be inserted inside a savepoint (a savepoint gets its own
-- sub-transaction id). The app uses INSERT ... ON CONFLICT DO NOTHING, never savepoints (D-029).

CREATE FUNCTION ledger_entry_same_tx_as_transfer() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF NOT EXISTS (SELECT 1
                   FROM transfers
                   WHERE id = NEW.transfer_id
                     AND xmin = pg_current_xact_id()::xid) THEN
        RAISE EXCEPTION 'entries for transfer % must be inserted in the transaction that created it',
            NEW.transfer_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER entries_same_tx_as_transfer
    BEFORE INSERT ON entries
    FOR EACH ROW EXECUTE FUNCTION ledger_entry_same_tx_as_transfer();

-- The app has no business writing Flyway's history; a fake "already applied" row could make
-- Flyway skip a real migration. Reading it stays allowed.
REVOKE INSERT ON flyway_schema_history FROM ledger_app;
