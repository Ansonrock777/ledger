package io.github.ansonrock777.ledger.reconciliation.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Which entries add up to one bank line? (BUILD-PROMPT 9.3 step 4, M7.1). Backtracking: try each
 * candidate in or out, abandon a branch as soon as it cannot work (pruning). Exponential in the
 * worst case, which is fine because the caller caps the input (20 candidates, groups of 5).
 */
public final class SubsetSum {

    private SubsetSum() {}

    /**
     * Up to {@code limit} different groups of {@code minSize..maxSize} candidates whose amounts sum
     * exactly to {@code target}. All amounts must be positive (callers pass absolute values of
     * same-direction amounts). Returns indexes into {@code amounts}, each group in ascending order.
     * Stopping at 2 is enough to tell "exactly one" (match) from "several" (do not guess).
     */
    public static List<List<Integer>> find(long[] amounts, long target, int minSize, int maxSize, int limit) {
        if (target <= 0 || Arrays.stream(amounts).anyMatch(a -> a <= 0)) {
            throw new IllegalArgumentException("target and amounts must be positive");
        }
        // Largest first: a too-big amount is rejected early, and "can the rest still reach the
        // target?" is answered by the next few amounts, which are the biggest left.
        Integer[] order = IntStream.range(0, amounts.length).boxed().toArray(Integer[]::new);
        Arrays.sort(
                order,
                Comparator.comparingLong((Integer i) -> amounts[i]).reversed().thenComparing(i -> i));
        long[] sorted = new long[amounts.length];
        for (int k = 0; k < order.length; k++) {
            sorted[k] = amounts[order[k]];
        }
        List<List<Integer>> found = new ArrayList<>();
        search(sorted, order, target, minSize, maxSize, limit, 0, 0, new ArrayList<>(), found);
        return found;
    }

    private static void search(
            long[] sorted,
            Integer[] order,
            long target,
            int minSize,
            int maxSize,
            int limit,
            int from,
            long sum,
            List<Integer> chosen,
            List<List<Integer>> found) {
        if (found.size() >= limit) {
            return; // enough solutions to decide
        }
        if (sum == target) {
            if (chosen.size() >= minSize) {
                found.add(chosen.stream().map(k -> order[k]).sorted().toList());
            }
            return; // all amounts are positive: adding more can only overshoot
        }
        int room = maxSize - chosen.size();
        if (room == 0) {
            return;
        }
        // Prune: even the biggest `room` amounts left cannot reach the target.
        long best = 0;
        for (int k = from; k < sorted.length && k < from + room; k++) {
            best += sorted[k];
        }
        if (sum + best < target) {
            return;
        }
        for (int k = from; k < sorted.length; k++) {
            if (sum + sorted[k] > target) {
                continue; // too big; a smaller one further on may still fit
            }
            chosen.add(k);
            search(sorted, order, target, minSize, maxSize, limit, k + 1, sum + sorted[k], chosen, found);
            chosen.removeLast();
            if (found.size() >= limit) {
                return;
            }
        }
    }
}
