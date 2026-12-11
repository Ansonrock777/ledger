package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.integrity.BalanceIntegrityJob;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.PropertyCheck;
import io.github.ansonrock777.ledger.support.Race;
import io.github.ansonrock777.ledger.transfer.TransferService.PostResult;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/**
 * T7 (BUILD-PROMPT 6.3): after many random operations, including ones that must fail, every
 * balance equals the sum of its entries, all entries total zero, balance_after is the running sum
 * and created_at never goes backwards. A plain-Java model predicts every outcome, so a wrong 201
 * or a wrong 422 is caught too, not only broken books.
 */
@IntegrationTest
class RandomOperationsTest {

    enum Kind {
        DEPOSIT,
        WITHDRAW,
        TRANSFER,
        SELF_TRANSFER,
        REVERSE,
        REPLAY
    }

    /** One generated operation; account fields are indexes into the run's small account pool. */
    record Op(Kind kind, int a, int b, long amount, int pick) {}

    static final int POOL = 4;

    @Autowired
    TransferService transfers;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    BalanceIntegrityJob integrity;

    @Test
    void T7_randomOperationsKeepTheBooksRight() {
        PropertyCheck.forAll(
                "T7 random operations",
                Long.getLong("prop.seed", RandomGenerator.getDefault().nextLong()),
                Integer.getInteger("prop.tries", 12),
                RandomOperationsTest::operations,
                this::runAgainstModel);
        assertThat(integrity.check().problems()).isEmpty();
    }

    private static List<Op> operations(RandomGenerator r) {
        List<Op> ops = new ArrayList<>();
        int n = r.nextInt(10, 50);
        for (int i = 0; i < n; i++) {
            Kind kind = Kind.values()[r.nextInt(Kind.values().length)];
            // Amounts often bigger than the balance, so insufficient funds is exercised a lot.
            ops.add(new Op(kind, r.nextInt(POOL), r.nextInt(POOL), r.nextLong(1, 5_000), r.nextInt(1_000)));
        }
        return ops;
    }

    /** A posted transfer the model remembers (for reversals and replays). */
    record Done(Posting posting, long transferId) {}

    private void runAgainstModel(List<Op> ops) {
        long[] account = new long[POOL];
        long[] model = new long[POOL];
        for (int i = 0; i < POOL; i++) {
            account[i] = fixtures.newUserAccount();
        }
        long outside = fixtures.outsideAccountId();
        long staff = fixtures.staffUserId();
        List<Done> posted = new ArrayList<>();
        List<Done> plainTransfers = new ArrayList<>();
        Set<Long> reversed = new HashSet<>();

        for (Op op : ops) {
            switch (op.kind()) {
                case DEPOSIT -> {
                    Posting p = posting("DEPOSIT", outside, account[op.a()], op.amount(), staff, null);
                    posted.add(new Done(p, expectCreated(p)));
                    model[op.a()] += op.amount();
                }
                case WITHDRAW -> {
                    Posting p = posting("WITHDRAWAL", account[op.a()], outside, op.amount(), staff, null);
                    if (model[op.a()] >= op.amount()) {
                        posted.add(new Done(p, expectCreated(p)));
                        model[op.a()] -= op.amount();
                    } else {
                        expectProblem(() -> transfers.post(p), HttpStatus.UNPROCESSABLE_CONTENT);
                    }
                }
                case TRANSFER, SELF_TRANSFER -> {
                    int to = op.kind() == Kind.SELF_TRANSFER ? op.a() : op.b();
                    Posting p = posting("TRANSFER", account[op.a()], account[to], op.amount(), staff, null);
                    if (op.a() == to) {
                        expectProblem(() -> transfers.post(p), HttpStatus.BAD_REQUEST);
                    } else if (model[op.a()] >= op.amount()) {
                        Done d = new Done(p, expectCreated(p));
                        posted.add(d);
                        plainTransfers.add(d);
                        model[op.a()] -= op.amount();
                        model[to] += op.amount();
                    } else {
                        expectProblem(() -> transfers.post(p), HttpStatus.UNPROCESSABLE_CONTENT);
                    }
                }
                case REVERSE -> {
                    if (plainTransfers.isEmpty()) {
                        continue;
                    }
                    Done original = plainTransfers.get(op.pick() % plainTransfers.size());
                    int from = indexOf(account, original.posting().fromAccountId());
                    int to = indexOf(account, original.posting().toAccountId());
                    long amount = original.posting().amountPaise();
                    if (reversed.contains(original.transferId())) {
                        expectProblem(
                                () -> transfers.reverse(original.transferId(), staff, key()), HttpStatus.CONFLICT);
                    } else if (model[to] < amount) {
                        expectProblem(
                                () -> transfers.reverse(original.transferId(), staff, key()),
                                HttpStatus.UNPROCESSABLE_CONTENT);
                    } else {
                        PostResult r = transfers.reverse(original.transferId(), staff, key());
                        assertThat(r.replayed()).isFalse();
                        reversed.add(original.transferId());
                        model[to] -= amount;
                        model[from] += amount;
                    }
                }
                case REPLAY -> {
                    if (posted.isEmpty()) {
                        continue;
                    }
                    Done earlier = posted.get(op.pick() % posted.size());
                    PostResult r = transfers.post(earlier.posting());
                    assertThat(r.replayed()).isTrue();
                    assertThat(r.transfer().id()).isEqualTo(earlier.transferId());
                }
            }
        }

        for (int i = 0; i < POOL; i++) {
            assertThat(fixtures.balance(account[i]))
                    .as("balance of pool account %d", i)
                    .isEqualTo(model[i]);
            assertThat(fixtures.accountProblems(account[i])).isEmpty();
        }
    }

    @Test
    void T7_concurrentRandomRunKeepsTheBooksRight() {
        int pool = 5;
        long[] account = new long[pool];
        for (int i = 0; i < pool; i++) {
            account[i] = fixtures.newUserAccount();
            fixtures.deposit(account[i], 100_000);
        }
        long outside = fixtures.outsideAccountId();
        long staff = fixtures.staffUserId();
        long seed = Long.getLong("prop.seed", RandomGenerator.getDefault().nextLong());
        AtomicLong netIn = new AtomicLong(); // deposits minus withdrawals that committed

        List<Race.Outcome<Integer>> outcomes = Race.run(8, thread -> {
            RandomGenerator r = PropertyCheck.random(seed + thread);
            int ok = 0;
            for (int i = 0; i < 40; i++) {
                int a = r.nextInt(pool);
                int b = (a + 1 + r.nextInt(pool - 1)) % pool; // always a different account
                long amount = r.nextLong(1, 40_000);
                int kind = r.nextInt(4);
                Posting p = switch (kind) {
                    case 0 -> posting("DEPOSIT", outside, account[a], amount, staff, null);
                    case 1 -> posting("WITHDRAWAL", account[a], outside, amount, staff, null);
                    default -> posting("TRANSFER", account[a], account[b], amount, staff, null);
                };
                try {
                    transfers.post(p);
                    ok++;
                    if (kind == 0) {
                        netIn.addAndGet(amount);
                    } else if (kind == 1) {
                        netIn.addAndGet(-amount);
                    }
                } catch (ApiProblem e) {
                    // Only "not enough money" may fail; anything else (a deadlock, a 500) fails the test.
                    assertThat(e.status()).as("seed %d", seed).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                }
            }
            return ok;
        });

        assertThat(outcomes)
                .allSatisfy(o -> assertThat(o.error()).as("seed %d", seed).isNull());
        long total = 0;
        for (long id : account) {
            assertThat(fixtures.balance(id)).isNotNegative();
            assertThat(fixtures.accountProblems(id)).isEmpty();
            total += fixtures.balance(id);
        }
        assertThat(total).as("money in the pool, seed %d", seed).isEqualTo(pool * 100_000L + netIn.get());
        assertThat(integrity.check().problems()).isEmpty();
    }

    /** A Posting with a fresh key and, for bank movements, a bank reference. */
    private static Posting posting(String kind, long from, long to, long amount, long by, Long reverses) {
        String ref = kind.equals("DEPOSIT") || kind.equals("WITHDRAWAL") ? "BANK-" + UUID.randomUUID() : null;
        return new Posting(kind, from, to, amount, by, key(), ref, null, reverses);
    }

    private long expectCreated(Posting p) {
        PostResult r = transfers.post(p);
        assertThat(r.replayed()).isFalse();
        return r.transfer().id();
    }

    private static void expectProblem(Runnable action, HttpStatus status) {
        try {
            action.run();
            fail("expected %s", status);
        } catch (ApiProblem e) {
            assertThat(e.status()).isEqualTo(status);
        }
    }

    private static int indexOf(long[] ids, long id) {
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == id) {
                return i;
            }
        }
        throw new IllegalArgumentException("not in pool: " + id);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
