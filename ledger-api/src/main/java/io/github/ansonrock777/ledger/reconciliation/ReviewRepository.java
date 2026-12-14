package io.github.ansonrock777.ledger.reconciliation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and the human decisions behind the break-review page (M7.2, M8). */
@Repository
class ReviewRepository {

    /** A bank statement line as the reviewer sees it (plus = money in). */
    record BankLineView(
            long id,
            long statementId,
            String bankLineId,
            LocalDate valueDate,
            long amountPaise,
            String reference,
            String description) {}

    /**
     * A ledger entry as the reviewer sees it, in the bank's view (deposit = plus), with the
     * customer account on the other side of the transfer.
     */
    record BookEntryView(
            long id,
            long transferId,
            String kind,
            String bankReference,
            long amountPaise,
            Long customerAccountId,
            Instant bookedAt) {}

    record MatchView(
            long id,
            long runId,
            String rule,
            String status,
            BankLineView line,
            List<BookEntryView> entries,
            Instant createdAt) {}

    record BreakView(
            long id,
            long runId,
            String type,
            String status,
            BankLineView line,
            BookEntryView entry,
            String note,
            Long explainedBy,
            String explainedByName,
            Instant explainedAt,
            Instant createdAt) {}

    private static final String LINE_COLUMNS =
            "l.id, l.statement_id, l.bank_line_id, l.value_date, l.amount, l.reference, l.description";

    private static final String ENTRY_SQL = """
            SELECT e.id, e.transfer_id, t.kind, t.bank_reference, -e.amount AS bank_amount, e.created_at,
                   (SELECT c.account_id FROM entries c WHERE c.transfer_id = e.transfer_id AND c.id <> e.id) AS customer
            FROM entries e JOIN transfers t ON t.id = e.transfer_id
            """;

    private final JdbcClient jdbc;

    ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- matches ----------

    List<MatchView> matches(String status, int limit) {
        List<Long> ids = jdbc.sql("SELECT id FROM matches WHERE status = :s ORDER BY id DESC LIMIT :limit")
                .param("s", status)
                .param("limit", limit)
                .query(Long.class)
                .list();
        return ids.stream().map(id -> match(id).orElseThrow()).toList();
    }

    Optional<MatchView> match(long id) {
        record Row(long id, long runId, String rule, String status, long lineId, Instant createdAt) {}
        return jdbc.sql("SELECT id, run_id, rule, status, statement_line_id, created_at FROM matches WHERE id = :id")
                .param("id", id)
                .query((rs, n) -> new Row(
                        rs.getLong("id"),
                        rs.getLong("run_id"),
                        rs.getString("rule"),
                        rs.getString("status"),
                        rs.getLong("statement_line_id"),
                        instant(rs, "created_at")))
                .optional()
                .map(r -> new MatchView(
                        r.id(),
                        r.runId(),
                        r.rule(),
                        r.status(),
                        line(r.lineId()),
                        jdbc.sql(ENTRY_SQL
                                        + " WHERE e.id IN (SELECT entry_id FROM match_entries WHERE match_id = :m)"
                                        + " ORDER BY e.id")
                                .param("m", r.id())
                                .query(ReviewRepository::entry)
                                .list(),
                        r.createdAt()));
    }

    /** SUGGESTED -> CONFIRMED or REJECTED. 0 rows: it does not exist or was already decided. */
    int decide(long matchId, String status, long staffUserId) {
        return jdbc.sql("""
                        UPDATE matches SET status = :status, decided_by = :by, decided_at = clock_timestamp()
                        WHERE id = :id AND status = 'SUGGESTED'
                        """)
                .param("status", status)
                .param("by", staffUserId)
                .param("id", matchId)
                .update();
    }

    // ---------- breaks ----------

    List<BreakView> breaks(String status, String type, int limit) {
        return jdbc
                .sql("""
                        SELECT id FROM breaks
                        WHERE (CAST(:status AS text) IS NULL OR status = :status)
                          AND (CAST(:type AS text) IS NULL OR type = :type)
                        ORDER BY id DESC LIMIT :limit
                        """)
                .param("status", status)
                .param("type", type)
                .param("limit", limit)
                .query(Long.class)
                .list()
                .stream()
                .map(id -> breakView(id).orElseThrow())
                .toList();
    }

    /** Counts per status and per type of the OPEN ones, for the list header. */
    Map<String, Long> breakCounts() {
        Map<String, Long> counts = new TreeMap<>();
        jdbc.sql("""
                        SELECT status AS k, count(*) AS n FROM breaks GROUP BY status
                        UNION ALL
                        SELECT 'OPEN_' || type, count(*) FROM breaks WHERE status = 'OPEN' GROUP BY type
                        """)
                .query((rs, n) -> counts.put(rs.getString("k"), rs.getLong("n")))
                .list();
        return counts;
    }

    long openBreaks() {
        return jdbc.sql("SELECT count(*) FROM breaks WHERE status = 'OPEN'")
                .query(Long.class)
                .single();
    }

    Optional<BreakView> breakView(long id) {
        record Row(
                long id,
                long runId,
                String type,
                String status,
                Long lineId,
                Long entryId,
                String note,
                Long by,
                String byName,
                Instant at,
                Instant createdAt) {}
        return jdbc.sql("""
                        SELECT b.id, b.run_id, b.type, b.status, b.statement_line_id, b.entry_id, b.note,
                               b.explained_by, u.username AS explained_by_name, b.explained_at, b.created_at
                        FROM breaks b LEFT JOIN users u ON u.id = b.explained_by
                        WHERE b.id = :id
                        """)
                .param("id", id)
                .query((rs, n) -> new Row(
                        rs.getLong("id"),
                        rs.getLong("run_id"),
                        rs.getString("type"),
                        rs.getString("status"),
                        (Long) rs.getObject("statement_line_id"),
                        (Long) rs.getObject("entry_id"),
                        rs.getString("note"),
                        (Long) rs.getObject("explained_by"),
                        rs.getString("explained_by_name"),
                        rs.getObject("explained_at") == null ? null : instant(rs, "explained_at"),
                        instant(rs, "created_at")))
                .optional()
                .map(r -> new BreakView(
                        r.id(),
                        r.runId(),
                        r.type(),
                        r.status(),
                        r.lineId() == null ? null : line(r.lineId()),
                        r.entryId() == null ? null : entry(r.entryId()),
                        r.note(),
                        r.by(),
                        r.byName(),
                        r.at(),
                        r.createdAt()));
    }

    /**
     * Unmatched OUTSIDE entries that could belong to this line: same amount within the window, or
     * the same reference letters and digits; for an ambiguous group also the smaller entries in the
     * same direction, the possible parts. A hint for the reviewer, nothing is decided here.
     */
    List<BookEntryView> candidateEntries(BankLineView line, int windowDays, boolean group) {
        return jdbc.sql(ENTRY_SQL + """
                        JOIN accounts a ON a.id = e.account_id AND a.type = 'OUTSIDE'
                        WHERE t.kind IN ('DEPOSIT', 'WITHDRAWAL')
                          AND NOT EXISTS (SELECT 1 FROM match_entries me WHERE me.entry_id = e.id AND NOT me.released)
                          AND (((-e.amount = :amount
                                     OR (:group AND (-e.amount > 0) = (:amount > 0) AND abs(e.amount) < abs(:amount)))
                                AND e.created_at >= (CAST(:from AS date)::timestamp AT TIME ZONE 'Asia/Kolkata')
                                AND e.created_at < ((CAST(:to AS date) + 1)::timestamp AT TIME ZONE 'Asia/Kolkata'))
                               OR (:ref <> '' AND upper(regexp_replace(t.bank_reference, '[^[:alnum:]]', '', 'g')) = :ref))
                        ORDER BY abs((e.created_at AT TIME ZONE 'Asia/Kolkata')::date - CAST(:date AS date)),
                                 abs(e.amount) DESC, e.id
                        LIMIT 20
                        """)
                .param("amount", line.amountPaise())
                .param("group", group)
                .param("date", line.valueDate())
                .param("from", line.valueDate().minusDays(windowDays))
                .param("to", line.valueDate().plusDays(windowDays))
                .param(
                        "ref",
                        io.github.ansonrock777.ledger.reconciliation.engine.References.normalize(line.reference()))
                .query(ReviewRepository::entry)
                .list();
    }

    /** A confirmed suggestion settles the open breaks of its line and entries (like an automatic match). */
    int closeBreaksSettledBy(long matchId, long staffUserId) {
        return jdbc.sql("""
                        UPDATE breaks
                        SET status = 'EXPLAINED', note = :note, explained_by = :by, explained_at = clock_timestamp()
                        WHERE status = 'OPEN'
                          AND (statement_line_id = (SELECT statement_line_id FROM matches WHERE id = :m)
                               OR entry_id IN (SELECT entry_id FROM match_entries WHERE match_id = :m))
                        """)
                .param("note", "Suggestion %d confirmed.".formatted(matchId))
                .param("by", staffUserId)
                .param("m", matchId)
                .update();
    }

    /** OPEN -> EXPLAINED. 0 rows: it does not exist or was already explained. */
    int explain(long breakId, String note, long staffUserId) {
        return jdbc.sql("""
                        UPDATE breaks SET status = 'EXPLAINED', note = :note, explained_by = :by,
                                          explained_at = clock_timestamp()
                        WHERE id = :id AND status = 'OPEN'
                        """)
                .param("note", note)
                .param("by", staffUserId)
                .param("id", breakId)
                .update();
    }

    boolean breakExists(long id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM breaks WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    boolean matchExists(long id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM matches WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    // ---------- rows ----------

    private BankLineView line(long id) {
        return jdbc.sql("SELECT " + LINE_COLUMNS + " FROM statement_lines l WHERE l.id = :id")
                .param("id", id)
                .query((rs, n) -> new BankLineView(
                        rs.getLong("id"),
                        rs.getLong("statement_id"),
                        rs.getString("bank_line_id"),
                        rs.getObject("value_date", LocalDate.class),
                        rs.getLong("amount"),
                        rs.getString("reference"),
                        rs.getString("description")))
                .single();
    }

    private BookEntryView entry(long id) {
        return jdbc.sql(ENTRY_SQL + " WHERE e.id = :id")
                .param("id", id)
                .query(ReviewRepository::entry)
                .single();
    }

    private static BookEntryView entry(ResultSet rs, int n) throws SQLException {
        return new BookEntryView(
                rs.getLong("id"),
                rs.getLong("transfer_id"),
                rs.getString("kind"),
                rs.getString("bank_reference"),
                rs.getLong("bank_amount"),
                (Long) rs.getObject("customer"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }
}
