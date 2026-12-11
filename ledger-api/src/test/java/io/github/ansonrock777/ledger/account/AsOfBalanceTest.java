package io.github.ansonrock777.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.account.AsOfBalance.Point;
import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M4.4: the three in-memory answers to "balance at time t" agree with each other. */
class AsOfBalanceTest {

    private static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    @Test
    void handPickedCases() {
        List<Point> entries = List.of(
                new Point(1, T0, 100),
                new Point(2, T0.plusSeconds(10), 150),
                new Point(3, T0.plusSeconds(10), 175), // same instant as seq 2: the later seq wins
                new Point(4, T0.plusSeconds(20), 75));
        long[][] cases = {
            // seconds after T0 (-1 = before everything), expected balance
            {-1, 0}, {0, 100}, {5, 100}, {10, 175}, {19, 175}, {20, 75}, {999, 75}
        };
        for (long[] c : cases) {
            Instant t = T0.plusSeconds(c[0]);
            assertThat(AsOfBalance.linear(entries, t))
                    .as("linear at +%ds", c[0])
                    .isEqualTo(c[1]);
            assertThat(AsOfBalance.binarySearch(entries, t))
                    .as("binary at +%ds", c[0])
                    .isEqualTo(c[1]);
            assertThat(AsOfBalance.floor(AsOfBalance.index(entries), t))
                    .as("tree at +%ds", c[0])
                    .isEqualTo(c[1]);
        }
        assertThat(AsOfBalance.binarySearch(List.of(), T0)).isZero();
        assertThat(AsOfBalance.floor(AsOfBalance.index(List.of()), T0)).isZero();
    }

    record Case(List<Point> entries, Instant t) {}

    @Test
    void binarySearchAndTreeMapEqualTheLinearScan() {
        PropertyCheck.forAll(
                "as-of balance: binary search = TreeMap.floorEntry = linear scan",
                random -> {
                    // Non-decreasing times with many ties (gap 0 is common), as in the real ledger.
                    int n = random.nextInt(0, 40);
                    List<Point> entries = new ArrayList<>();
                    long second = 0;
                    long balance = 0;
                    for (int seq = 1; seq <= n; seq++) {
                        second += random.nextInt(0, 3);
                        balance += random.nextLong(-1_000, 1_000);
                        entries.add(new Point(seq, T0.plusSeconds(second), balance));
                    }
                    Instant t = T0.plusSeconds(random.nextLong(-2, second + 3));
                    return new Case(entries, t);
                },
                c -> {
                    long expected = AsOfBalance.linear(c.entries(), c.t());
                    assertThat(AsOfBalance.binarySearch(c.entries(), c.t())).isEqualTo(expected);
                    assertThat(AsOfBalance.floor(AsOfBalance.index(c.entries()), c.t()))
                            .isEqualTo(expected);
                });
    }
}
