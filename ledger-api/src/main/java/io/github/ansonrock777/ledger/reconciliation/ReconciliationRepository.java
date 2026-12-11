package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.reconciliation.engine.BankLine;
import io.github.ansonrock777.ledger.reconciliation.engine.BookEntry;
import io.github.ansonrock777.ledger.reconciliation.engine.Break;
import io.github.ansonrock777.ledger.reconciliation.engine.Match;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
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
                        WHERE (e.created_at AT TIME ZONE 'Asia/Kolkata')::date BETWEEN :from AND :to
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
