package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.Race;
import io.github.ansonrock777.ledger.support.Race.Outcome;
import io.github.ansonrock777.ledger.transfer.TransferService.PostResult;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** M4.3: a transfer is undone by a new REVERSAL, never by editing history. */
@IntegrationTest
class ReversalTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransferService transfers;

    @Test
    void staffReversalSendsTheMoneyBackAndWritesAnAuditRow() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);

        reverse(original, key(), fixtures.asStaff())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("REVERSAL"))
                .andExpect(jsonPath("$.reversesTransferId").value(original))
                .andExpect(jsonPath("$.fromAccountId").value(ravi))
                .andExpect(jsonPath("$.toAccountId").value(asha))
                .andExpect(jsonPath("$.amountPaise").value(4_000));

        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(fixtures.balance(ravi)).isZero();
        // The original is still there, unchanged: history is append-only.
        assertThat(jdbc.sql("SELECT count(*) FROM entries WHERE transfer_id = :t")
                        .param("t", original)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM audit_log
                        WHERE action = 'REVERSAL' AND actor_user_id = :by
                          AND (detail->>'reversesTransferId')::bigint = :t
                        """)
                        .param("by", fixtures.staffUserId())
                        .param("t", original)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(fixtures.accountProblems(asha)).isEmpty();
        assertThat(fixtures.accountProblems(ravi)).isEmpty();
    }

    @Test
    void secondReversalIs409AndSameKeyRetryIsAReplay() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);
        String key = key();

        reverse(original, key, fixtures.asStaff()).andExpect(status().isCreated());
        reverse(original, key, fixtures.asStaff())
                .andExpect(status().isOk())
                .andExpect(header().string(TransferController.REPLAYED, "true"));
        reverse(original, key(), fixtures.asStaff())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Transfer %d has already been reversed.".formatted(original)));

        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(reversalsOf(original)).isEqualTo(1);
    }

    @Test
    void tenReversalsAtOnceReverseOnce() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);
        long staff = fixtures.staffUserId();

        // Different keys: the reverse-once unique index (not idempotency) must stop the other nine.
        List<Outcome<PostResult>> outcomes = Race.run(10, i -> transfers.reverse(original, staff, key()));

        assertThat(outcomes.stream().filter(Outcome::ok)).hasSize(1);
        assertThat(outcomes.stream().filter(o -> !o.ok()))
                .hasSize(9)
                .allSatisfy(o -> assertThat(o.error())
                        .isInstanceOfSatisfying(
                                ApiProblem.class, p -> assertThat(p.status()).isEqualTo(HttpStatus.CONFLICT)));
        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(reversalsOf(original)).isEqualTo(1);
    }

    @Test
    void tenSameKeyReversalsAtOnceAreOneReversalAndNineReplays() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);
        long staff = fixtures.staffUserId();
        String key = key();

        List<Outcome<PostResult>> outcomes = Race.run(10, i -> transfers.reverse(original, staff, key));

        assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).isNull());
        assertThat(outcomes.stream().filter(o -> !o.value().replayed())).hasSize(1);
        assertThat(outcomes.stream().map(o -> o.value().transfer()).distinct()).hasSize(1);
        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(reversalsOf(original)).isEqualTo(1);
    }

    @Test
    void receiverWhoSpentTheMoneyBlocksTheReversalWith422() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);
        fixtures.transfer(ravi, fixtures.newUserAccount(), 3_000);

        reverse(original, key(), fixtures.asStaff())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Insufficient funds"));

        assertThat(fixtures.balance(ravi)).isEqualTo(1_000);
        assertThat(reversalsOf(original)).isZero();
    }

    @Test
    void onlyTransfersCanBeReversed() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        long deposit = fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);

        reverse(deposit, key(), fixtures.asStaff())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Cannot reverse"));

        long reversal = transfers
                .reverse(original, fixtures.staffUserId(), key())
                .transfer()
                .id();
        reverse(reversal, key(), fixtures.asStaff()).andExpect(status().isUnprocessableContent());

        reverse(Long.MAX_VALUE, key(), fixtures.asStaff()).andExpect(status().isNotFound());
    }

    @Test
    void usersCannotReverseEvenTheirOwnTransfers() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long original = fixtures.transfer(asha, ravi, 4_000);

        reverse(original, key(), fixtures.asOwnerOf(asha)).andExpect(status().isForbidden());

        assertThat(fixtures.balance(ravi)).isEqualTo(4_000);
        assertThat(reversalsOf(original)).isZero();
    }

    @Test
    void sameKeyForADifferentReversalIs409NotAWrongReplay() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long first = fixtures.transfer(asha, ravi, 1_000);
        long second = fixtures.transfer(asha, ravi, 1_000); // same accounts, same amount
        String key = key();

        reverse(first, key, fixtures.asStaff()).andExpect(status().isCreated());
        reverse(second, key, fixtures.asStaff()).andExpect(status().isConflict());

        assertThat(reversalsOf(second)).isZero();
    }

    private ResultActions reverse(long transferId, String key, RequestPostProcessor who) throws Exception {
        return mvc.perform(post("/transfers/%d/reverse".formatted(transferId))
                .with(who)
                .header(TransferController.IDEMPOTENCY_KEY, key));
    }

    private long reversalsOf(long transferId) {
        return jdbc.sql("SELECT count(*) FROM transfers WHERE reverses_transfer_id = :t")
                .param("t", transferId)
                .query(Long.class)
                .single();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
