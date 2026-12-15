package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.PostgresTestDatabase;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Guide S8: a stuck transaction must not make everyone behind it wait for ever. */
@IntegrationTest
class LockTimeoutTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PostgreSQLContainer postgres;

    @Test
    void everyAppConnectionHasBothTimeouts() {
        assertThat(show("lock_timeout")).isEqualTo("5s");
        assertThat(show("statement_timeout")).isEqualTo("30s");
    }

    @Test
    void aTransferStuckBehindALockFailsFastSavesNothingAndCanBeRetried() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 1_000);
        String key = UUID.randomUUID().toString();

        try (Connection stuck = PostgresTestDatabase.connectAsApp(postgres)) {
            stuck.setAutoCommit(false);
            try (PreparedStatement lock = stuck.prepareStatement("SELECT 1 FROM accounts WHERE id = ? FOR UPDATE")) {
                lock.setLong(1, asha);
                lock.executeQuery();
            }
            transfer(asha, ravi, key)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(jsonPath("$.title").value("Busy"));
            stuck.rollback();
        }
        assertThat(jdbc.sql("SELECT count(*) FROM transfers WHERE idempotency_key = :k")
                        .param("k", key)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(fixtures.balance(asha)).isEqualTo(1_000);

        transfer(asha, ravi, key).andExpect(status().isCreated()); // same key, lock gone
        assertThat(fixtures.balance(asha)).isEqualTo(900);
    }

    /** The login reads the users table too. "We could not check" must not look like a wrong password. */
    @Test
    void aLoginThatCannotBeCheckedIsBusyNotUnauthorized() throws Exception {
        try (Connection stuck = PostgresTestDatabase.connectAsOwner(postgres)) {
            stuck.setAutoCommit(false);
            stuck.createStatement().execute("LOCK TABLE users IN ACCESS EXCLUSIVE MODE");
            mvc.perform(get("/me").with(httpBasic("anyone", "pw")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(jsonPath("$.title").value("Busy"));
            stuck.rollback();
        }
        mvc.perform(get("/me").with(httpBasic("anyone", "pw"))).andExpect(status().isUnauthorized());
    }

    private ResultActions transfer(long from, long to, String key) throws Exception {
        return mvc.perform(post("/transfers")
                .with(fixtures.asOwnerOf(from))
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 100}".formatted(from, to)));
    }

    private String show(String setting) {
        return jdbc.sql("SELECT current_setting(:s)")
                .param("s", setting)
                .query(String.class)
                .single();
    }
}
