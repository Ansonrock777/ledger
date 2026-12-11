package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Each database guard from BUILD-PROMPT 5.3/5.4, proved on its own: the statement is refused and
 * the error names the constraint. Every attempt runs in a transaction that is rolled back.
 */
@IntegrationTest
class ConstraintGuardsTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    TransactionTemplate tx;

    @Test
    void sameIdempotencyKeyTwiceForOneUserIsRefused() {
        refused("transfers_idempotency", () -> {
            String key = "k-" + UUID.randomUUID();
            insertTransfer("TRANSFER", key, null, null);
            insertTransfer("TRANSFER", key, null, null);
        });
    }

    @Test
    void aTransferCanBeReversedOnlyOnce() {
        long original = fixtures.transfer(fundedAccount(1_000), fixtures.newUserAccount(), 1_000);
        refused("transfers_reverse_once", () -> {
            insertTransfer("REVERSAL", "r1-" + UUID.randomUUID(), null, original);
            insertTransfer("REVERSAL", "r2-" + UUID.randomUUID(), null, original);
        });
    }

    @Test
    void reversalMustPointAtATransferAndOthersMustNot() {
        long original = fixtures.transfer(fundedAccount(500), fixtures.newUserAccount(), 500);
        refused("transfers_reversal_link", () -> insertTransfer("REVERSAL", "r-" + UUID.randomUUID(), null, null));
        refused("transfers_reversal_link", () -> insertTransfer("TRANSFER", "t-" + UUID.randomUUID(), null, original));
    }

    @Test
    void depositsAndWithdrawalsNeedABankReference() {
        refused(
                "transfers_bank_reference_required",
                () -> insertTransfer("DEPOSIT", "d-" + UUID.randomUUID(), null, null));
        refused(
                "transfers_bank_reference_required",
                () -> insertTransfer("WITHDRAWAL", "w-" + UUID.randomUUID(), null, null));
    }

    @Test
    void anEntryOfZeroPaiseIsRefused() {
        long account = fixtures.newUserAccount();
        refused("entries_amount_check", () -> {
            long t = insertTransfer("TRANSFER", "z-" + UUID.randomUUID(), null, null);
            insertEntry(t, account, 0, 1);
        });
    }

    @Test
    void twoEntriesWithTheSameSequenceNumberOnOneAccountAreRefused() {
        long account = fixtures.newUserAccount();
        long other = fixtures.newUserAccount();
        refused("entries_account_seq", () -> {
            long t1 = insertTransfer("TRANSFER", "s1-" + UUID.randomUUID(), null, null);
            long t2 = insertTransfer("TRANSFER", "s2-" + UUID.randomUUID(), null, null);
            insertEntry(t1, account, 100, 1);
            insertEntry(t2, other, 100, 1);
            insertEntry(t2, account, 100, 1); // seq 1 again on the same account
        });
    }

    @Test
    void oneTransferCannotHaveTwoEntriesOnTheSameAccount() {
        long account = fixtures.newUserAccount();
        refused("entries_one_per_account", () -> {
            long t = insertTransfer("TRANSFER", "o-" + UUID.randomUUID(), null, null);
            insertEntry(t, account, 100, 1);
            insertEntry(t, account, -100, 2);
        });
    }

    @Test
    void theSameBankFileAndTheSameBankLineAreRefusedTwice() {
        String sha = LedgerFixtures.sha256Hex(UUID.randomUUID().toString());
        refused("statements_file_sha256_key", () -> {
            insertStatement(sha);
            insertStatement(sha);
        });
        String bankLineId = "B-" + UUID.randomUUID();
        refused("statement_lines_bank_line_id_key", () -> {
            long s = insertStatement(LedgerFixtures.sha256Hex(UUID.randomUUID().toString()));
            insertLine(s, bankLineId);
            insertLine(s, bankLineId);
        });
    }

    @Test
    void moneyColumnsAreBigintPaise() {
        Map<String, List<String>> money = Map.of(
                "accounts", List.of("balance"),
                "entries", List.of("amount", "balance_after"),
                "statement_lines", List.of("amount"));
        money.forEach((table, columns) -> columns.forEach(column -> assertThat(jdbc.sql(
                                "SELECT data_type FROM information_schema.columns WHERE table_name = :t AND column_name = :c")
                        .param("t", table)
                        .param("c", column)
                        .query(String.class)
                        .single())
                .as("%s.%s", table, column)
                .isEqualTo("bigint")));
    }

    @Test
    void appCannotWriteFlywayHistory() {
        refusedAny(
                "permission denied for table flyway_schema_history",
                () -> jdbc.sql("""
                        INSERT INTO flyway_schema_history
                            (installed_rank, version, description, type, script, installed_by, execution_time, success)
                        VALUES (999, '999', 'fake', 'SQL', 'V999__fake.sql', 'ledger_app', 0, true)
                        """).update());
    }

    private long fundedAccount(long paise) {
        long account = fixtures.newUserAccount();
        fixtures.deposit(account, paise);
        return account;
    }

    private long insertTransfer(String kind, String key, String bankReference, Long reverses) {
        return jdbc.sql("""
                        INSERT INTO transfers (kind, initiated_by, idempotency_key, request_hash, bank_reference, reverses_transfer_id)
                        VALUES (:kind, :by, :key, :hash, :ref, :rev) RETURNING id
                        """)
                .param("kind", kind)
                .param("by", fixtures.staffUserId())
                .param("key", key)
                .param("hash", LedgerFixtures.sha256Hex(key))
                .param("ref", bankReference)
                .param("rev", reverses)
                .query(Long.class)
                .single();
    }

    private void insertEntry(long transferId, long accountId, long amount, long seq) {
        jdbc.sql("""
                        INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq)
                        VALUES (:t, :a, :amount, :amount, :seq)
                        """)
                .param("t", transferId)
                .param("a", accountId)
                .param("amount", amount)
                .param("seq", seq)
                .update();
    }

    private long insertStatement(String sha) {
        return jdbc.sql(
                        "INSERT INTO statements (filename, file_sha256, uploaded_by) VALUES ('g.csv', :sha, :by) RETURNING id")
                .param("sha", sha)
                .param("by", fixtures.staffUserId())
                .query(Long.class)
                .single();
    }

    private void insertLine(long statementId, String bankLineId) {
        jdbc.sql("""
                        INSERT INTO statement_lines (statement_id, bank_line_id, value_date, amount, reference)
                        VALUES (:s, :b, DATE '2026-12-01', 100, 'REF')
                        """).param("s", statementId).param("b", bankLineId).update();
    }

    private void refused(String constraint, Runnable statements) {
        refusedAny(constraint, statements);
    }

    /** Runs the statements in a transaction that is always rolled back and expects the named refusal. */
    private void refusedAny(String expectedMessage, Runnable statements) {
        fixtures.staffUserId(); // make sure the shared staff user exists outside the rolled-back transaction
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            assertThatThrownBy(statements::run)
                    .isInstanceOf(DataAccessException.class)
                    .rootCause()
                    .hasMessageContaining(expectedMessage);
        });
    }
}
