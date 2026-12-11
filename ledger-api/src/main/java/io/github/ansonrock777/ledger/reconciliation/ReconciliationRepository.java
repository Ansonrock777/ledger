package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.reconciliation.engine.BankLine;
import io.github.ansonrock777.ledger.reconciliation.engine.BookEntry;
import io.github.ansonrock777.ledger.reconciliation.engine.Break;
import io.github.ansonrock777.ledger.reconciliation.engine.Match;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler.Pair;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** All SQL of reconciliation, in plain sight. */
@Repository
class ReconciliationRepository {

    /** Arbitrary constant: the advisory lock that lets one reconciliation run at a time. */
    static final long RUN_LOCK = 0x4C45444745520001L;

    record DateRange(LocalDate from, LocalDate to) {}

    private final JdbcClient jdbc;

    ReconciliationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Two runs at once could both see an entry as unmatched; the unique indexes would then fail
     * one of them half-way. A transaction-level advisory lock simply makes the second run wait.
     */
    /** The database clock now (after the lock), so started_at and finished_at come from one clock. */
    Instant now() {
        return jdbc.sql("SELECT clock_timestamp()")
                .query((rs, n) -> rs.getObject(1, OffsetDateTime.class).toInstant())
                .single();
    }

    void lockRuns() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:k)")
                .param("k", RUN_LOCK)
                .query((rs, n) -> Boolean.TRUE)
                .single();
    }

    boolean statementExists(long statementId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM statements WHERE id = :s)")
                .param("s", statementId)
                .query(Boolean.class)
                .single();
    }

    Optional<DateRange> statementDates(long statementId) {
        return jdbc.sql("""
                        SELECT min(value_date) AS lo, max(value_date) AS hi
                        FROM statement_lines WHERE statement_id = :s HAVING count(*) > 0
                        """)
                .param("s", statementId)
                .query((rs, n) ->
                        new DateRange(rs.getObject("lo", LocalDate.class), rs.getObject("hi", LocalDate.class)))
                .optional();
    }

    /** The statement's lines that are not in a live (not rejected) match yet. */
    List<BankLine> unmatchedLines(long statementId) {
        return jdbc.sql("""
                        SELECT l.id, l.value_date, l.amount, l.reference
                        FROM statement_lines l
                        WHERE l.statement_id = :s
                          AND NOT EXISTS (SELECT 1 FROM matches m
                                          WHERE m.statement_line_id = l.id AND m.status <> 'REJECTED')
                        ORDER BY l.id
                        """)
                .param("s", statementId)
                .query((rs, n) -> new BankLine(
                        rs.getLong("id"),
                        rs.getObject("value_date", LocalDate.class),
                        rs.getLong("amount"),
                        rs.getString("reference")))
                .list();
    }

    /**
     * Unmatched OUTSIDE entries of deposits and withdrawals booked in the date range (Kolkata
     * days). Turned into the bank's view: the OUTSIDE entry of a deposit is minus, the bank sees
     * plus, so amount = -entry.amount.
     */
    List<BookEntry> unmatchedEntries(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT e.id, (e.created_at AT TIME ZONE 'Asia/Kolkata')::date AS booked,
                               -e.amount AS bank_amount, t.bank_reference
                        FROM entries e
                        JOIN accounts a ON a.id = e.account_id AND a.type = 'OUTSIDE'
                        JOIN transfers t ON t.id = e.transfer_id AND t.kind IN ('DEPOSIT', 'WITHDRAWAL')
                        -- The column itself is compared (not a function of it), so the
                        -- (account_id, created_at) index can be used: Kolkata midnight to midnight.
                        WHERE e.created_at >= (CAST(:from AS date)::timestamp AT TIME ZONE 'Asia/Kolkata')
                          AND e.created_at < ((CAST(:to AS date) + 1)::timestamp AT TIME ZONE 'Asia/Kolkata')
                          AND NOT EXISTS (SELECT 1 FROM match_entries me WHERE me.entry_id = e.id AND NOT me.released)
                        ORDER BY e.id
                        """)
                .param("from", from)
                .param("to", to)
                .query((rs, n) -> new BookEntry(
                        rs.getLong("id"),
                        rs.getObject("booked", LocalDate.class),
                        rs.getLong("bank_amount"),
                        rs.getString("bank_reference")))
                .list();
    }

    long insertRun(long statementId, long startedBy, Instant startedAt, int matched, int suggested, int breaks) {
        return jdbc.sql("""
                        INSERT INTO reconciliation_runs (statement_id, started_by, started_at, matched, suggested, breaks)
                        VALUES (:s, :by, :at, :m, :sg, :b) RETURNING id
                        """)
                .param("s", statementId)
                .param("by", startedBy)
                .param("at", startedAt.atOffset(ZoneOffset.UTC))
                .param("m", matched)
                .param("sg", suggested)
                .param("b", breaks)
                .query(Long.class)
                .single();
    }

    long insertMatch(long runId, Match m) {
        long matchId = jdbc.sql("""
                        INSERT INTO matches (run_id, statement_line_id, rule, status)
                        VALUES (:r, :l, :rule, :status) RETURNING id
                        """)
                .param("r", runId)
                .param("l", m.lineId())
                .param("rule", m.rule().name())
                .param("status", m.suggested() ? "SUGGESTED" : "CONFIRMED")
                .query(Long.class)
                .single();
        for (long entryId : m.entryIds()) {
            jdbc.sql("INSERT INTO match_entries (match_id, entry_id) VALUES (:m, :e)")
                    .param("m", matchId)
                    .param("e", entryId)
                    .update();
        }
        return matchId;
    }

    /** Pairs a human rejected (for this statement's lines): never proposed again. */
    Set<Pair> rejectedPairs(long statementId) {
        return Set.copyOf(jdbc.sql("""
                        SELECT m.statement_line_id, me.entry_id
                        FROM matches m
                        JOIN match_entries me ON me.match_id = m.id
                        JOIN statement_lines l ON l.id = m.statement_line_id
                        WHERE m.status = 'REJECTED' AND l.statement_id = :s
                        """)
                .param("s", statementId)
                .query((rs, n) -> new Pair(rs.getLong("statement_line_id"), rs.getLong("entry_id")))
                .list());
    }

    /** Lines (of any statement) in a live match with a value date in the range: to spot a second copy. */
    List<BankLine> matchedLines(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT l.id, l.value_date, l.amount, l.reference
                        FROM statement_lines l
                        WHERE l.value_date BETWEEN :from AND :to
                          AND EXISTS (SELECT 1 FROM matches m WHERE m.statement_line_id = l.id AND m.status <> 'REJECTED')
                        ORDER BY l.id
                        """)
                .param("from", from)
                .param("to", to)
                .query((rs, n) -> new BankLine(
                        rs.getLong("id"),
                        rs.getObject("value_date", LocalDate.class),
                        rs.getLong("amount"),
                        rs.getString("reference")))
                .list();
    }

    /**
     * A line or entry that is matched now no longer needs an explanation: its open breaks from
     * earlier runs are closed, with a note saying which run matched it.
     */
    int closeBreaksSolvedBy(long runId, long staffUserId, Match m) {
        return jdbc.sql("""
                        UPDATE breaks
                        SET status = 'EXPLAINED', note = :note, explained_by = :by, explained_at = clock_timestamp()
                        WHERE status = 'OPEN' AND (statement_line_id = :l OR entry_id = ANY(:e))
                        """)
                .param("note", "Matched (%s) in reconciliation run %d.".formatted(m.rule(), runId))
                .param("by", staffUserId)
                .param("l", m.lineId())
                .param("e", m.entryIds().toArray(Long[]::new))
                .update();
    }

    /** True if an earlier run already raised this break (same type, same line and entry). */
    boolean breakExists(Break b) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM breaks WHERE type = :t"
                        + " AND coalesce(statement_line_id, 0) = coalesce(CAST(:l AS bigint), 0)"
                        + " AND coalesce(entry_id, 0) = coalesce(CAST(:e AS bigint), 0))")
                .param("t", b.type().name())
                .param("l", b.lineId())
                .param("e", b.entryId())
                .query(Boolean.class)
                .single();
    }

    /** A break already raised by an earlier run (same type and same line/entry) is not raised again. */
    void insertBreak(long runId, Break b) {
        jdbc.sql("""
                        INSERT INTO breaks (run_id, type, statement_line_id, entry_id)
                        VALUES (:r, :t, :l, :e)
                        ON CONFLICT DO NOTHING
                        """)
                .param("r", runId)
                .param("t", b.type().name())
                .param("l", b.lineId())
                .param("e", b.entryId())
                .update();
    }
}
