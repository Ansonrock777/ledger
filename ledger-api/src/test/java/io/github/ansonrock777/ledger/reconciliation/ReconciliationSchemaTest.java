package io.github.ansonrock777.ledger.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * V8 guards: each reconciliation table allows exactly one human decision and nothing else.
 * Every case runs in its own transaction that is rolled back (a refused statement aborts it).
 */
@IntegrationTest
class ReconciliationSchemaTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    TransactionTemplate tx;

    /** A run with one suggested match (line + entry) and one open break, inside the current transaction. */
    record Setup(long runId, long matchId, long entryId, long breakId) {}

    private Setup setup() {
        long statement = jdbc.sql("""
                        INSERT INTO statements (filename, file_sha256, uploaded_by)
                        VALUES ('s.csv', :sha, :by) RETURNING id
                        """)
                .param("sha", LedgerFixtures.sha256Hex(UUID.randomUUID().toString()))
                .param("by", fixtures.staffUserId())
                .query(Long.class)
                .single();
        long line = jdbc.sql("""
                        INSERT INTO statement_lines (statement_id, bank_line_id, value_date, amount, reference)
                        VALUES (:s, :b, DATE '2026-12-01', 500, 'INV-1') RETURNING id
                        """)
                .param("s", statement)
                .param("b", "S-" + UUID.randomUUID())
                .query(Long.class)
                .single();
        long entry = fixtures.outsideEntryOf(fixtures.deposit(fixtures.newUserAccount(), 500));
        long run = jdbc.sql("""
                        INSERT INTO reconciliation_runs (statement_id, started_by, started_at, matched, suggested, breaks)
                        VALUES (:s, :by, clock_timestamp(), 0, 1, 1) RETURNING id
                        """)
                .param("s", statement)
                .param("by", fixtures.staffUserId())
                .query(Long.class)
                .single();
        long match =
                jdbc.sql("""
                        INSERT INTO matches (run_id, statement_line_id, rule, status)
                        VALUES (:r, :l, 'FUZZY_REF', 'SUGGESTED') RETURNING id
                        """).param("r", run).param("l", line).query(Long.class).single();
        jdbc.sql("INSERT INTO match_entries (match_id, entry_id) VALUES (:m, :e)")
                .param("m", match)
                .param("e", entry)
                .update();
        long brk =
                jdbc.sql("""
                        INSERT INTO breaks (run_id, type, statement_line_id) VALUES (:r, 'MISSING_IN_LEDGER', :l) RETURNING id
                        """).param("r", run).param("l", line).query(Long.class).single();
        return new Setup(run, match, entry, brk);
    }

    private void inRolledBackTx(Consumer<Setup> body) {
        tx.executeWithoutResult(status -> {
            try {
                body.accept(setup());
            } finally {
                status.setRollbackOnly();
            }
        });
    }

    private void refused(String sql, String message) {
        inRolledBackTx(s -> assertThatThrownBy(() -> jdbc.sql(sql)
                        .param("m", s.matchId())
                        .param("b", s.breakId())
                        .param("r", s.runId())
                        .update())
                .as(sql)
                .rootCause() // Spring wraps the Postgres error; its own text is in the root cause
                .hasMessageContaining(message));
    }

    @Test
    void theOneAllowedDecisionPerTableWorks() {
        inRolledBackTx(s -> {
            jdbc.sql(
                            "UPDATE matches SET status = 'REJECTED', decided_by = :by, decided_at = clock_timestamp() WHERE id = :m")
                    .param("by", fixtures.staffUserId())
                    .param("m", s.matchId())
                    .update();
            // Rejecting frees the entry (trigger), so it can be matched again.
            assertThat(jdbc.sql("SELECT released FROM match_entries WHERE match_id = :m")
                            .param("m", s.matchId())
                            .query(Boolean.class)
                            .single())
                    .isTrue();
            jdbc.sql("""
                            UPDATE breaks SET status = 'EXPLAINED', note = 'bank fee', explained_by = :by,
                                              explained_at = clock_timestamp()
                            WHERE id = :b
                            """)
                    .param("by", fixtures.staffUserId())
                    .param("b", s.breakId())
                    .update();
        });
    }

    @Test
    void everyOtherChangeIsRefused() {
        refused("UPDATE matches SET status = 'CONFIRMED' WHERE id = :m", "decided");
        refused("UPDATE matches SET rule = 'EXACT' WHERE id = :m", "permission denied"); // no UPDATE grant on rule
        refused("UPDATE breaks SET status = 'EXPLAINED' WHERE id = :b", "breaks_explanation_complete");
        refused("DELETE FROM matches WHERE id = :m", "permission denied");
        refused("DELETE FROM breaks WHERE id = :b", "permission denied");
        refused("UPDATE reconciliation_runs SET matched = 9 WHERE id = :r", "permission denied");
        refused(
                "UPDATE match_entries SET released = true WHERE match_id = :m",
                "after its match was rejected"); // only a rejection releases entries
    }

    @Test
    void aDecidedMatchOrExplainedBreakCannotChangeAgain() {
        inRolledBackTx(s -> {
            jdbc.sql(
                            "UPDATE matches SET status = 'CONFIRMED', decided_by = :by, decided_at = clock_timestamp() WHERE id = :m")
                    .param("by", fixtures.staffUserId())
                    .param("m", s.matchId())
                    .update();
            assertThatThrownBy(() -> jdbc.sql("UPDATE matches SET status = 'REJECTED' WHERE id = :m")
                            .param("m", s.matchId())
                            .update())
                    .rootCause()
                    .hasMessageContaining("can only go from SUGGESTED");
        });
    }

    @Test
    void rowsCannotBeInsertedHalfWayAlongTheirOneWayPath() {
        // An entry inserted as already released could sit in two live matches at once.
        refused(
                "INSERT INTO match_entries (match_id, entry_id, released) SELECT :m, entry_id, true"
                        + " FROM match_entries WHERE match_id = :m",
                "must start");
        refused(
                "INSERT INTO breaks (run_id, type, statement_line_id, status, note, explained_by, explained_at)"
                        + " SELECT :r, 'DUPLICATE_BANK_LINE', statement_line_id, 'EXPLAINED', 'x', decided_by, now()"
                        + " FROM matches WHERE id = :m",
                "must start");
        // A rejected suggestion must say who rejected it.
        refused(
                "INSERT INTO matches (run_id, statement_line_id, rule, status)"
                        + " SELECT :r, statement_line_id, 'FUZZY_REF', 'REJECTED' FROM breaks WHERE id = :b",
                "matches_suggestion_decided_by_someone");
    }

    @Test
    void theAppRoleCanOnlyUpdateTheDecisionColumns() {
        for (String table : List.of("reconciliation_runs", "matches", "match_entries", "breaks")) {
            for (String privilege : List.of("DELETE", "TRUNCATE")) {
                assertThat(jdbc.sql("SELECT has_table_privilege('ledger_app', :t, :p)")
                                .param("t", table)
                                .param("p", privilege)
                                .query(Boolean.class)
                                .single())
                        .as("%s on %s", privilege, table)
                        .isFalse();
            }
        }
        assertThat(columnUpdate("matches", "status")).isTrue();
        assertThat(columnUpdate("matches", "rule")).isFalse();
        assertThat(columnUpdate("breaks", "note")).isTrue();
        assertThat(columnUpdate("breaks", "type")).isFalse();
        assertThat(columnUpdate("reconciliation_runs", "matched")).isFalse();
    }

    private boolean columnUpdate(String table, String column) {
        return jdbc.sql("SELECT has_column_privilege('ledger_app', :t, :c, 'UPDATE')")
                .param("t", table)
                .param("c", column)
                .query(Boolean.class)
                .single();
    }
}
