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
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO accounts (type) VALUES ('OUTSIDE')")
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("accounts_single_outside");
    }

    @Test
    void userAccountCannotBeCreatedWithNegativeBalance() {
        long owner = fixtures.newUser("USER");
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO accounts (owner_user_id, type, balance) VALUES (:o, 'USER', -1)")
                        .param("o", owner)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("accounts_balance_non_negative");
    }

    @Test
    void userBalanceCannotBeUpdatedBelowZero() {
        long account = fixtures.newUserAccount();
        assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET balance = -1 WHERE id = :id")
                        .param("id", account)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("accounts_balance_non_negative");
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
        assertThatThrownBy(() ->
                        jdbc.sql("INSERT INTO accounts (type) VALUES ('USER')").update())
                .rootCause()
                .hasMessageContaining("accounts_owner_matches_type");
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
}
