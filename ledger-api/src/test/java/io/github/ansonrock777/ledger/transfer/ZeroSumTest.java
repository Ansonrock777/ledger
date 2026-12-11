package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.PostgresTestDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * T6: the deferred zero-sum trigger. Entries that do not add up to zero, or a transfer with fewer
 * than two entries, make the COMMIT fail, so a buggy caller can never save half a transfer.
 */
@IntegrationTest
class ZeroSumTest {

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    PostgreSQLContainer postgres;

    @Test
    void entriesCannotBeAddedToAnAlreadyCommittedTransfer() {
        // A balanced pair keeps SUM = 0, so only "same transaction as the transfer" can stop this.
        long transferId = fixtures.deposit(fixtures.newUserAccount(), 3_000);
        long c = fixtures.newUserAccount();
        long d = fixtures.newUserAccount();
        fixtures.deposit(d, 1_000);

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    fixtures.insertEntry(transferId, c, +1_000);
                    fixtures.insertEntry(transferId, d, -1_000);
                }))
                .rootCause()
                .hasMessageContaining("must be inserted in the transaction that created it");

        assertThat(jdbc.sql("SELECT count(*) FROM entries WHERE transfer_id = :t")
                        .param("t", transferId)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
        assertThat(fixtures.balance(c)).isZero();
        assertThat(fixtures.balance(d)).isEqualTo(1_000);
    }

    /**
     * Each zero-sum trigger must work on its own (defence in depth). Switch the other one off
     * inside a transaction (DDL in Postgres is transactional), force the deferred checks to run
     * now with SET CONSTRAINTS ALL IMMEDIATE, and roll everything back.
     */
    @ParameterizedTest
    @CsvSource({"transfers, transfers_have_entries", "entries, entries_zero_sum"})
    void eachZeroSumTriggerCatchesAnUnbalancedTransferOnItsOwn(String otherTable, String otherTrigger)
            throws SQLException {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        long by = fixtures.staffUserId();
        try (Connection owner = PostgresTestDatabase.connectAsOwner(postgres)) {
            owner.setAutoCommit(false);
            try (Statement st = owner.createStatement()) {
                st.execute("ALTER TABLE " + otherTable + " DISABLE TRIGGER " + otherTrigger);
                long t;
                try (var rs = st.executeQuery(
                        "INSERT INTO transfers (kind, initiated_by, idempotency_key, request_hash) VALUES ('TRANSFER', "
                                + by + ", 'iso-" + UUID.randomUUID() + "', '" + "a".repeat(64)
                                + "') RETURNING id")) {
                    rs.next();
                    t = rs.getLong(1);
                }
                st.execute("INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq) VALUES (" + t
                        + ", " + asha + ", -500, -500, 1), (" + t + ", " + ravi + ", 400, 400, 1)");
                assertThatThrownBy(() -> st.execute("SET CONSTRAINTS ALL IMMEDIATE"))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("is unbalanced");
            } finally {
                owner.rollback();
            }
        }
    }

    @Test
    void T6_unbalancedEntriesFailAtCommit() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        AtomicLong transferId = new AtomicLong();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    transferId.set(fixtures.insertTransferRow("TRANSFER", null));
                    fixtures.insertEntry(transferId.get(), asha, -5_000);
                    fixtures.insertEntry(transferId.get(), ravi, +4_000); // 1,000 paise created from nothing
                }))
                .rootCause()
                .hasMessageContaining("is unbalanced")
                .hasMessageContaining("summing to -1000");

        assertNothingSaved(transferId.get());
        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(fixtures.balance(ravi)).isZero();
    }

    @Test
    void T6_transferWithOneEntryFailsAtCommit() {
        long asha = fixtures.newUserAccount();
        AtomicLong transferId = new AtomicLong();
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    transferId.set(fixtures.insertTransferRow("DEPOSIT", "BANK-ONE-SIDED"));
                    fixtures.insertEntry(transferId.get(), asha, +5_000);
                }))
                .rootCause()
                .hasMessageContaining("1 entries");
        assertNothingSaved(transferId.get());
    }

    @Test
    void T6_transferWithNoEntriesFailsAtCommit() {
        // Zero entries sum to zero too: the transfer-level trigger catches this case.
        AtomicLong transferId = new AtomicLong();
        assertThatThrownBy(() ->
                        tx.executeWithoutResult(status -> transferId.set(fixtures.insertTransferRow("TRANSFER", null))))
                .rootCause()
                .hasMessageContaining("0 entries");
        assertNothingSaved(transferId.get());
    }

    @Test
    void checkWaitsForCommitSoTheSecondEntryCanArrive() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 7_000);
        long id = tx.execute(status -> {
            long t = fixtures.insertTransferRow("TRANSFER", null);
            fixtures.insertEntry(t, asha, -7_000);
            // Here the transfer is unbalanced (-7000), yet no error: the trigger is DEFERRED.
            fixtures.insertEntry(t, ravi, +7_000);
            return t;
        });
        assertThat(jdbc.sql("SELECT sum(amount) FROM entries WHERE transfer_id = :t")
                        .param("t", id)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(fixtures.balance(ravi)).isEqualTo(7_000);
    }

    @Test
    void nowIsFrozenForTheWholeTransactionButClockTimestampMoves() {
        // Why created_at uses clock_timestamp() (BUILD-PROMPT 5.5): now() is the transaction START time.
        record Times(Instant now1, Instant clock1, Instant now2, Instant clock2) {}
        Times t = tx.execute(status -> {
            Instant now1 = jdbc.sql("SELECT now()").query(Instant.class).single();
            Instant clock1 =
                    jdbc.sql("SELECT clock_timestamp()").query(Instant.class).single();
            jdbc.sql("SELECT pg_sleep(0.05)").query().listOfRows();
            Instant now2 = jdbc.sql("SELECT now()").query(Instant.class).single();
            Instant clock2 =
                    jdbc.sql("SELECT clock_timestamp()").query(Instant.class).single();
            return new Times(now1, clock1, now2, clock2);
        });
        assertThat(t.now2()).isEqualTo(t.now1());
        assertThat(t.clock2()).isAfter(t.clock1());
    }

    private void assertNothingSaved(long transferId) {
        long rows = jdbc.sql("SELECT count(*) FROM transfers WHERE id = :t")
                        .param("t", transferId)
                        .query(Long.class)
                        .single()
                + jdbc.sql("SELECT count(*) FROM entries WHERE transfer_id = :t")
                        .param("t", transferId)
                        .query(Long.class)
                        .single();
        assertThat(rows).as("rows left by a failed transfer").isZero();
    }
}
