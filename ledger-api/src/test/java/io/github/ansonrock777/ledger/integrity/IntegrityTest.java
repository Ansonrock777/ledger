package io.github.ansonrock777.ledger.integrity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.integrity.BalanceIntegrityJob.Report;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.transfer.Posting;
import io.github.ansonrock777.ledger.transfer.TransferService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.support.SimpleTriggerContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * M4.5: the integrity check passes on the real ledger and catches each kind of damage. Damage is
 * done inside a transaction that is rolled back (the check joins it, so it sees the damage), so
 * the shared test database stays correct.
 */
@IntegrationTest
class IntegrityTest {

    @Autowired
    BalanceIntegrityJob job;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    MockMvc mvc;

    @Autowired
    TransferService transfers;

    @Test
    void theLedgerBuiltByAllTestsSoFarIsConsistent() throws Exception {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        fixtures.transfer(asha, fixtures.newUserAccount(), 2_500);

        assertThat(job.check().problems()).isEmpty();
        mvc.perform(get("/admin/integrity").with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.problems").isEmpty());
    }

    @Test
    void catchesACachedBalanceThatDisagreesWithTheEntries() {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);

        Report report = damaged(status -> jdbc.sql("UPDATE accounts SET balance = balance + 1 WHERE id = :id")
                .param("id", asha)
                .update());

        assertThat(report.ok()).isFalse();
        assertThat(report.problems()).contains("account %d: balance 10001 != sum of entries 10000".formatted(asha));
    }

    @Test
    void catchesMoneyCreatedOutOfNothingAndAWrongBalanceAfter() {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);

        Report report = damaged(status -> {
            // One unbalanced entry (the zero-sum trigger would refuse it at COMMIT; we never commit).
            long t = fixtures.insertTransferRow("DEPOSIT", "BANK-DAMAGE");
            jdbc.sql("""
                            INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq)
                            VALUES (:t, :a, 500, 99999, 2)
                            """).param("t", t).param("a", asha).update();
            jdbc.sql("UPDATE accounts SET balance = 10500, entry_seq = 2 WHERE id = :a")
                    .param("a", asha)
                    .update();
        });

        assertThat(report.problems())
                .anyMatch(p -> p.startsWith("all entries sum to "))
                .contains("account %d seq 2: balance_after 99999 != running sum 10500".formatted(asha));
    }

    @Test
    void catchesTimeGoingBackwardsAsSeqGoesUp() {
        long source = fixtures.newUserAccount();
        long asha = fixtures.newUserAccount();
        fixtures.deposit(source, 10_000);

        Report report = damaged(status -> {
            // Ten minutes in the past, after the source's real deposit was entered "now".
            fixtures.transferAt(source, asha, 100, Instant.now().minus(10, ChronoUnit.MINUTES));
        });

        assertThat(report.problems())
                .contains("account %d seq 2: created_at is earlier than seq 1's".formatted(source));
    }

    @Test
    void aClockThatStepsBackCannotMakeTimeGoBackwardsInTheLedger() {
        long source = fixtures.newUserAccount();
        long asha = fixtures.newUserAccount();
        fixtures.deposit(source, 10_000);
        // Asha's last entry is "an hour from now", as if the clock had been ahead and then stepped back.
        Instant ahead = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        fixtures.transferAt(source, asha, 1_000, ahead);

        transfers.post(new Posting(
                "TRANSFER",
                asha,
                fixtures.newUserAccount(),
                300,
                fixtures.ownerOf(asha),
                "clock-" + ahead,
                null,
                null,
                null));

        Instant newest = jdbc.sql("SELECT created_at FROM entries WHERE account_id = :a AND seq = 2")
                .param("a", asha)
                .query((rs, n) ->
                        rs.getObject(1, java.time.OffsetDateTime.class).toInstant())
                .single();
        assertThat(newest).isAfterOrEqualTo(ahead);
        assertThat(job.check().problems()).isEmpty();
    }

    @Test
    void theDailyRunIsScheduledAtTwoInTheMorningAndWorks(
            @Autowired org.springframework.scheduling.config.ScheduledTaskHolder scheduler) {
        Instant midnightUtc = Instant.parse("2026-12-11T00:00:00Z");
        assertThat(scheduler.getScheduledTasks())
                .extracting(t -> t.getTask())
                .anySatisfy(t -> assertThat(t)
                        .isInstanceOfSatisfying(
                                org.springframework.scheduling.config.CronTask.class,
                                cron -> assertThat(cron.getTrigger()
                                                .nextExecution(new SimpleTriggerContext(
                                                        midnightUtc, midnightUtc, midnightUtc)))
                                        .isEqualTo(Instant.parse("2026-12-11T20:30:00Z")))); // 02:00 in Kolkata
        job.daily();
    }

    /** Without its own annotation daily() still runs, but without the snapshot and the longer timeout. */
    @Test
    void theDailyRunHasItsOwnSnapshotTransaction() throws Exception {
        Transactional own = BalanceIntegrityJob.class.getDeclaredMethod("daily").getAnnotation(Transactional.class);
        assertThat(own).isNotNull();
        assertThat(own.isolation()).isEqualTo(Isolation.REPEATABLE_READ);
    }

    @Test
    void theScanGetsTenMinutesButOnlyInsideItsTransaction() {
        String during = tx.execute(status -> {
            job.check();
            return statementTimeout();
        });
        assertThat(during).isEqualTo("10min");
        assertThat(statementTimeout()).isEqualTo("30s"); // not leaked into the pool
    }

    private String statementTimeout() {
        return jdbc.sql("SELECT current_setting('statement_timeout')")
                .query(String.class)
                .single();
    }

    @Test
    void catchesAGapInTheEntryNumbers() {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);

        Report report = damaged(status -> jdbc.sql("UPDATE accounts SET entry_seq = 5 WHERE id = :a")
                .param("a", asha)
                .update());

        assertThat(report.problems()).contains("account %d: 1 entries, max seq 1, entry_seq 5".formatted(asha));
    }

    /** Applies the damage, runs the check in the same transaction, rolls everything back. */
    private Report damaged(Consumer<org.springframework.transaction.TransactionStatus> damage) {
        return tx.execute(status -> {
            damage.accept(status);
            Report report = job.check();
            status.setRollbackOnly();
            return report;
        });
    }
}
