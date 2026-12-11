package io.github.ansonrock777.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** M1.1: the database itself refuses a second OUTSIDE account and a negative USER balance. */
@IntegrationTest
class AccountSchemaTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    TransactionTemplate tx;

    @Test
    void exactlyOneOutsideAccountExists() {
        assertThat(jdbc.sql("SELECT count(*) FROM accounts WHERE type = 'OUTSIDE'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void secondOutsideAccountIsRefused() {
        assertRefused(
                "accounts_single_outside",
                () -> jdbc.sql("INSERT INTO accounts (type) VALUES ('OUTSIDE')").update());
    }

    @Test
    void userAccountCannotBeCreatedWithNegativeBalance() {
        long owner = fixtures.newUser("USER");
        assertRefused(
                "accounts_balance_non_negative",
                () -> jdbc.sql("INSERT INTO accounts (owner_user_id, type, balance) VALUES (:o, 'USER', -1)")
                        .param("o", owner)
                        .update());
    }

    @Test
    void userBalanceCannotBeUpdatedBelowZero() {
        long account = fixtures.newUserAccount();
        assertRefused(
                "accounts_balance_non_negative",
                () -> jdbc.sql("UPDATE accounts SET balance = -1 WHERE id = :id")
                        .param("id", account)
                        .update());
        assertThat(fixtures.balance(account)).isZero();
    }

    @Test
    void outsideAccountMayGoNegative() {
        // Rolled back, so the shared OUTSIDE balance still equals the sum of its entries afterwards.
        long outside = fixtures.outsideAccountId();
        tx.executeWithoutResult(status -> {
            jdbc.sql("UPDATE accounts SET balance = balance - 1000000 WHERE id = :id")
                    .param("id", outside)
                    .update();
            assertThat(fixtures.balance(outside)).isNegative();
            status.setRollbackOnly();
        });
    }

    @Test
    void userAccountMustHaveAnOwnerAndOutsideMustNot() {
        assertRefused(
                "accounts_owner_matches_type",
                () -> jdbc.sql("INSERT INTO accounts (type) VALUES ('USER')").update());
        long owner = fixtures.newUser("USER");
        assertRefused(
                "accounts_owner_matches_type",
                () -> jdbc.sql("INSERT INTO accounts (owner_user_id, type) VALUES (:o, 'OUTSIDE')")
                        .param("o", owner)
                        .update());
    }

    @Test
    void appMayUpdateOnlyBalanceAndEntrySeq() {
        long account = fixtures.newUserAccount();
        long otherUser = fixtures.newUser("USER");
        assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET owner_user_id = :u WHERE id = :id")
                        .param("u", otherUser)
                        .param("id", account)
                        .update())
                .isInstanceOf(DataAccessException.class)
                .rootCause()
                .hasMessageContaining("permission denied for table accounts");
    }

    @Test
    void appCannotDeleteAccounts() {
        long account = fixtures.newUserAccount();
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM accounts WHERE id = :id")
                        .param("id", account)
                        .update())
                .rootCause()
                .hasMessageContaining("permission denied for table accounts");
    }

    /**
     * Expects the statement to be refused, naming {@code constraint}. Runs in a transaction that is
     * rolled back either way, so a broken guard cannot leave bad rows in the shared test database.
     */
    private void assertRefused(String constraint, Runnable statement) {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            assertThatThrownBy(statement::run)
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .rootCause()
                    .hasMessageContaining(constraint);
        });
    }
}
