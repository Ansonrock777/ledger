package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;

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

/** M3: many transfers at the same moment. Money must never be lost, created or overspent. */
@IntegrationTest
class ConcurrencyTest {

    @Autowired
    TransferService transfers;

    @Autowired
    LedgerFixtures fixtures;

    @Test
    void T2_hundredConcurrentTransfersFiftySucceed() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 5_000); // money for exactly 50 transfers of 100 paise
        long ashaUser = fixtures.ownerOf(asha);

        List<Outcome<PostResult>> outcomes = Race.run(100, i -> transfers.post(transfer(asha, ravi, 100, ashaUser)));

        long succeeded = outcomes.stream().filter(Outcome::ok).count();
        long insufficient = outcomes.stream()
                .filter(o -> isStatus(o, HttpStatus.UNPROCESSABLE_CONTENT))
                .count();
        List<String> otherErrors = outcomes.stream()
                .filter(o -> !o.ok() && !isStatus(o, HttpStatus.UNPROCESSABLE_CONTENT))
                .map(o -> o.error().toString())
                .distinct()
                .toList();

        assertThat(otherErrors).as("unexpected errors").isEmpty();
        assertThat(succeeded).as("transfers that went through").isEqualTo(50);
        assertThat(insufficient).as("transfers refused for lack of money").isEqualTo(50);
        assertThat(fixtures.balance(asha)).isZero();
        assertThat(fixtures.balance(ravi)).isEqualTo(5_000);
        assertThat(fixtures.accountProblems(asha)).isEmpty();
        assertThat(fixtures.accountProblems(ravi)).isEmpty();
    }

    @Test
    void T3_opposingAndCyclicTransfersNeverDeadlock() {
        long a = fixtures.newUserAccount();
        long b = fixtures.newUserAccount();
        long c = fixtures.newUserAccount();
        for (long account : List.of(a, b, c)) {
            fixtures.deposit(account, 100_000);
        }
        long[][] routes = {{a, b}, {b, a}, {b, c}, {c, a}}; // A<->B opposite ways, plus the cycle A->B->C->A
        List<Long> owners = List.of(fixtures.ownerOf(a), fixtures.ownerOf(b), fixtures.ownerOf(c));
        List<Long> accounts = List.of(a, b, c);

        List<Outcome<PostResult>> outcomes = Race.run(120, i -> {
            long[] route = routes[i % routes.length];
            long by = owners.get(accounts.indexOf(route[0]));
            return transfers.post(transfer(route[0], route[1], 100, by));
        });

        List<String> errors = outcomes.stream()
                .filter(o -> !o.ok())
                .map(o -> o.error().getClass().getSimpleName() + ": " + rootMessage(o.error()))
                .distinct()
                .toList();
        assertThat(errors).as("errors (40P01 = deadlock detected)").isEmpty();
        // 30 transfers per route: a sends 30, receives 60; b sends 60, receives 30; c sends 30, receives 30.
        assertThat(fixtures.balance(a)).isEqualTo(103_000);
        assertThat(fixtures.balance(b)).isEqualTo(97_000);
        assertThat(fixtures.balance(c)).isEqualTo(100_000);
        for (long account : List.of(a, b, c)) {
            assertThat(fixtures.accountProblems(account)).isEmpty();
        }
    }

    @Test
    void T1_sameRequestTenTimesConcurrentlyMovesMoneyOnce() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        Posting same = transfer(asha, ravi, 2_500, fixtures.ownerOf(asha));

        // The second..tenth INSERT ... ON CONFLICT wait on the unique index until the first commits,
        // then find the stored key and replay it (BUILD-PROMPT 6.1 step 5).
        List<Outcome<PostResult>> outcomes = Race.run(10, i -> transfers.post(same));

        assertThat(outcomes).allMatch(Outcome::ok);
        assertThat(outcomes.stream().filter(o -> !o.value().replayed())).hasSize(1);
        assertThat(outcomes.stream().map(o -> o.value().transfer()).distinct()).hasSize(1);
        assertThat(fixtures.balance(asha)).isEqualTo(7_500);
        assertThat(fixtures.balance(ravi)).isEqualTo(2_500);
    }

    @Test
    void sameKeyWithTenDifferentAmountsAtOnceMovesOneOfThem() {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        long by = fixtures.ownerOf(asha);
        String key = UUID.randomUUID().toString();

        List<Outcome<PostResult>> outcomes = Race.run(
                10, i -> transfers.post(new Posting("TRANSFER", asha, ravi, 100 + i, by, key, null, null, null)));

        List<Outcome<PostResult>> won = outcomes.stream().filter(Outcome::ok).toList();
        assertThat(won).hasSize(1);
        assertThat(outcomes.stream().filter(o -> isStatus(o, HttpStatus.CONFLICT)))
                .hasSize(9);
        assertThat(fixtures.balance(ravi))
                .isEqualTo(won.getFirst().value().transfer().amountPaise());
        assertThat(fixtures.accountProblems(asha)).isEmpty();
    }

    @Test
    void withdrawalsTransfersAndReversalsAtOnceNeverOverdraw() {
        // Ravi holds 1,000 that Asha sent. Everyone wants it at the same moment: a withdrawal, a
        // transfer back to Asha (the opposite direction) and a reversal. Exactly one can have it.
        long staff = fixtures.staffUserId();
        long outside = fixtures.outsideAccountId();
        for (int round = 0; round < 10; round++) {
            long asha = fixtures.newUserAccount();
            long ravi = fixtures.newUserAccount();
            fixtures.deposit(asha, 1_000);
            long original = fixtures.transfer(asha, ravi, 1_000);
            long raviUser = fixtures.ownerOf(ravi);

            List<Outcome<PostResult>> outcomes = Race.run(9, i -> switch (i % 3) {
                case 0 ->
                    transfers.post(new Posting(
                            "WITHDRAWAL",
                            ravi,
                            outside,
                            1_000,
                            staff,
                            UUID.randomUUID().toString(),
                            "W",
                            null,
                            null));
                case 1 -> transfers.post(transfer(ravi, asha, 1_000, raviUser));
                default -> transfers.reverse(original, staff, UUID.randomUUID().toString());
            });

            assertThat(outcomes.stream().filter(Outcome::ok)).hasSize(1);
            assertThat(outcomes.stream().filter(o -> !o.ok()))
                    .allMatch(o -> isStatus(o, HttpStatus.UNPROCESSABLE_CONTENT) || isStatus(o, HttpStatus.CONFLICT));
            assertThat(fixtures.balance(ravi)).isZero();
            assertThat(fixtures.accountProblems(ravi)).isEmpty();
            assertThat(fixtures.accountProblems(asha)).isEmpty();
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String m = String.valueOf(root.getMessage());
        return m.length() > 160 ? m.substring(0, 160) : m;
    }

    static Posting transfer(long from, long to, long paise, long initiatedBy) {
        return new Posting(
                "TRANSFER", from, to, paise, initiatedBy, UUID.randomUUID().toString(), null, null, null);
    }

    static boolean isStatus(Outcome<?> o, HttpStatus status) {
        return o.error() instanceof ApiProblem p && p.status() == status;
    }
}
