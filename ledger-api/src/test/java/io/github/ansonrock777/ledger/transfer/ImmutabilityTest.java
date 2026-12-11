package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.PostgresTestDatabase;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * T5: history cannot be edited by hand. Two layers (defence in depth):
 * 1. ledger_app has no UPDATE/DELETE/TRUNCATE rights on transfers and entries;
 * 2. triggers refuse those operations for everyone, even the owner (a superuser).
 */
@IntegrationTest
class ImmutabilityTest {

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PostgreSQLContainer postgres;

    @Test
    void T5_handEditOfEntryIsRefused() throws SQLException {
        long asha = fixtures.newUserAccount();
        long transferId = fixtures.deposit(asha, 100_000);
        long entryId = jdbc.sql("SELECT id FROM entries WHERE transfer_id = :t AND account_id = :a")
                .param("t", transferId)
                .param("a", asha)
                .query(Long.class)
                .single();

        // Layer 1: the app role has no rights to change or remove rows.
        try (Connection app = PostgresTestDatabase.connectAsApp(postgres)) {
            assertRefused(app, "UPDATE entries SET amount = 999999 WHERE id = ?", entryId, "permission denied");
            assertRefused(app, "DELETE FROM entries WHERE id = ?", entryId, "permission denied");
            assertRefused(app, "TRUNCATE entries", null, "permission denied");
        }

        // Layer 2: even the owner, who has every right, is stopped by the triggers.
        try (Connection owner = PostgresTestDatabase.connectAsOwner(postgres)) {
            assertRefused(owner, "UPDATE entries SET amount = 999999 WHERE id = ?", entryId, "append-only");
            assertRefused(owner, "DELETE FROM entries WHERE id = ?", entryId, "append-only");
            assertRefused(owner, "TRUNCATE entries CASCADE", null, "append-only");
        }

        long amount = jdbc.sql("SELECT amount FROM entries WHERE id = :id")
                .param("id", entryId)
                .query(Long.class)
                .single();
        assertThat(amount).isEqualTo(100_000);
    }

    @Test
    void transfersAreAppendOnlyToo() throws SQLException {
        long transferId = fixtures.deposit(fixtures.newUserAccount(), 5_000);
        try (Connection app = PostgresTestDatabase.connectAsApp(postgres)) {
            assertRefused(app, "UPDATE transfers SET memo = 'edited' WHERE id = ?", transferId, "permission denied");
            assertRefused(app, "DELETE FROM transfers WHERE id = ?", transferId, "permission denied");
        }
        try (Connection owner = PostgresTestDatabase.connectAsOwner(postgres)) {
            assertRefused(owner, "UPDATE transfers SET memo = 'edited' WHERE id = ?", transferId, "append-only");
            assertRefused(owner, "DELETE FROM transfers WHERE id = ?", transferId, "append-only");
            assertRefused(owner, "TRUNCATE transfers CASCADE", null, "append-only");
        }
    }

    @Test
    void statementLinesAreAppendOnlyToo() throws SQLException {
        long statementId = jdbc.sql("""
                        INSERT INTO statements (filename, file_sha256, uploaded_by)
                        VALUES ('t5.csv', :sha, :by) RETURNING id
                        """)
                .param(
                        "sha",
                        LedgerFixtures.sha256Hex(java.util.UUID.randomUUID().toString()))
                .param("by", fixtures.staffUserId())
                .query(Long.class)
                .single();
        long lineId = jdbc.sql("""
                        INSERT INTO statement_lines (statement_id, bank_line_id, value_date, amount, reference)
                        VALUES (:s, :b, DATE '2026-12-01', 50000, 'INV-1') RETURNING id
                        """)
                .param("s", statementId)
                .param("b", "B-" + java.util.UUID.randomUUID())
                .query(Long.class)
                .single();
        try (Connection app = PostgresTestDatabase.connectAsApp(postgres)) {
            assertRefused(app, "UPDATE statement_lines SET amount = 1 WHERE id = ?", lineId, "permission denied");
            assertRefused(app, "DELETE FROM statement_lines WHERE id = ?", lineId, "permission denied");
        }
        try (Connection owner = PostgresTestDatabase.connectAsOwner(postgres)) {
            assertRefused(owner, "UPDATE statement_lines SET amount = 1 WHERE id = ?", lineId, "append-only");
            assertRefused(owner, "DELETE FROM statement_lines WHERE id = ?", lineId, "append-only");
            assertRefused(owner, "TRUNCATE statement_lines CASCADE", null, "append-only");
        }
    }

    @Test
    void appRoleHasOnlySelectAndInsertOnLedgerTables() {
        for (String table : List.of("transfers", "entries", "statements", "statement_lines")) {
            for (String privilege : List.of("SELECT", "INSERT", "UPDATE", "DELETE", "TRUNCATE")) {
                boolean has = jdbc.sql("SELECT has_table_privilege('ledger_app', :t, :p)")
                        .param("t", table)
                        .param("p", privilege)
                        .query(Boolean.class)
                        .single();
                assertThat(has)
                        .as("%s on %s", privilege, table)
                        .isEqualTo(privilege.equals("SELECT") || privilege.equals("INSERT"));
            }
        }
    }

    private static void assertRefused(Connection c, String sql, Long id, String expectedMessage) {
        assertThatThrownBy(() -> {
                    if (id == null) {
                        try (Statement st = c.createStatement()) {
                            st.execute(sql);
                        }
                    } else {
                        try (PreparedStatement ps = c.prepareStatement(sql)) {
                            ps.setLong(1, id);
                            ps.executeUpdate();
                        }
                    }
                })
                .as(sql)
                .isInstanceOf(SQLException.class)
                .hasMessageContaining(expectedMessage);
    }
}
