-- V4 (M1.3): every transfer's entries add up to zero, and a transfer has at least 2 entries.
--
-- Deferred: the two entries of a transfer are inserted one at a time, so after the first INSERT
-- the sum is not zero yet. INITIALLY DEFERRED runs the check at COMMIT, when all entries exist.
-- If the Java code has a bug (one entry, wrong sign, wrong amount) the commit fails and nothing
-- is saved.
--
-- Two triggers call the same check: one per entry row, and one per transfer row, because a
-- transfer with zero entries sums to zero too, and no entry trigger would ever fire for it.

CREATE FUNCTION ledger_check_transfer_balanced() RETURNS trigger
    LANGUAGE plpgsql AS
$$
DECLARE
    checked_id BIGINT;
    total      BIGINT;
    n          BIGINT;
BEGIN
    IF TG_TABLE_NAME = 'entries' THEN
        checked_id := NEW.transfer_id;
    ELSE
        checked_id := NEW.id;
    END IF;

    SELECT coalesce(sum(amount), 0), count(*)
    INTO total, n
    FROM entries
    WHERE transfer_id = checked_id;

    IF n < 2 OR total <> 0 THEN
        RAISE EXCEPTION 'transfer % is unbalanced: % entries summing to % paise (need >= 2 entries summing to 0)',
            checked_id, n, total
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER entries_zero_sum
    AFTER INSERT ON entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION ledger_check_transfer_balanced();

CREATE CONSTRAINT TRIGGER transfers_have_entries
    AFTER INSERT ON transfers
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION ledger_check_transfer_balanced();
