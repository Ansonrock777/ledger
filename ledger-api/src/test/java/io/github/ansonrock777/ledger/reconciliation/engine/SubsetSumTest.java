package io.github.ansonrock777.ledger.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M7.1: backtracking subset sum with caps, counting up to 2 solutions. */
class SubsetSumTest {

    @Test
    void theOneGroupThatPaysOneLine() {
        long[] amounts = {500, 999, 400, 70, 600};
        assertThat(SubsetSum.find(amounts, 1500, 2, 5, 2)).containsExactly(List.of(0, 2, 4));
    }

    @Test
    void twoDifferentGroupsMeanDoNotGuess() {
        // 500 + 1000 and 700 + 800 both make 1500.
        long[] amounts = {500, 1000, 700, 800};
        assertThat(SubsetSum.find(amounts, 1500, 2, 5, 2)).hasSize(2);
        // Two equal entries are two different groups too: entry 1 or entry 2 with the 500.
        assertThat(SubsetSum.find(new long[] {500, 1000, 1000}, 1500, 2, 5, 2)).hasSize(2);
    }

    @Test
    void capsAreRespected() {
        long[] amounts = {100, 100, 100, 100, 100, 100};
        assertThat(SubsetSum.find(amounts, 600, 2, 5, 2))
                .as("6 parts > group cap 5")
                .isEmpty();
        assertThat(SubsetSum.find(new long[] {1500, 300}, 1500, 2, 5, 2))
                .as("a single entry is not a group")
                .isEmpty();
        assertThatThrownBy(() -> SubsetSum.find(new long[] {-1, 2}, 1, 2, 5, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    record Case(long[] amounts, long target, int maxSize) {

        @Override
        public String toString() {
            return "amounts=%s target=%d maxSize=%d".formatted(Arrays.toString(amounts), target, maxSize);
        }
    }

    @Test
    void everyGroupSumsExactlyUsesEachEntryOnceAndCountsAgreeWithBruteForce() {
        PropertyCheck.forAll(
                "subset sum vs brute force",
                r -> {
                    int n = r.nextInt(0, 11);
                    long[] amounts = new long[n];
                    for (int i = 0; i < n; i++) {
                        amounts[i] = r.nextLong(1, 30);
                    }
                    return new Case(amounts, r.nextLong(1, 80), r.nextInt(2, 6));
                },
                c -> {
                    List<List<Integer>> found = SubsetSum.find(c.amounts(), c.target(), 2, c.maxSize(), 2);
                    for (List<Integer> g : found) {
                        assertThat(new HashSet<>(g))
                                .as("each entry at most once")
                                .hasSameSizeAs(g);
                        assertThat(g.size()).isBetween(2, c.maxSize());
                        assertThat(g.stream().mapToLong(i -> c.amounts()[i]).sum())
                                .isEqualTo(c.target());
                    }
                    assertThat(new HashSet<>(found)).as("no group twice").hasSameSizeAs(found);
                    assertThat(found.size()).isEqualTo(Math.min(2, bruteForce(c)));
                });
    }

    /** Every subset, by bitmask: obviously right, exponential, fine for 10 items. */
    private static int bruteForce(Case c) {
        int count = 0;
        for (int mask = 0; mask < (1 << c.amounts().length); mask++) {
            List<Integer> g = new ArrayList<>();
            long sum = 0;
            for (int i = 0; i < c.amounts().length; i++) {
                if ((mask & (1 << i)) != 0) {
                    g.add(i);
                    sum += c.amounts()[i];
                }
            }
            if (sum == c.target() && g.size() >= 2 && g.size() <= c.maxSize()) {
                count++;
            }
        }
        return count;
    }
}
