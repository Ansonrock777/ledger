package io.github.ansonrock777.ledger.account;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The as-of balance question in plain Java (M4.4), three ways, so the SQL can be checked against
 * them: "what was the balance at time t?" = balance_after of the last entry with createdAt <= t,
 * or 0 if there is none. Entries are given in seq order; createdAt never decreases as seq grows
 * (BUILD-PROMPT 5.5, checked by the integrity job), and several entries may share one instant.
 */
public final class AsOfBalance {

    /** One entry of one account: its number, its time and the balance right after it. */
    public record Point(long seq, Instant at, long balanceAfter) {}

    private AsOfBalance() {}

    /** O(n): walk every entry. Obviously right, used as the reference. */
    public static long linear(List<Point> bySeq, Instant t) {
        long balance = 0;
        for (Point p : bySeq) {
            if (p.at().isAfter(t)) {
                break;
            }
            balance = p.balanceAfter();
        }
        return balance;
    }

    /**
     * O(log n): find the first entry AFTER t (upper bound); the one before it is the answer. Upper
     * bound, not "any match", so that among entries at the same instant the last one (highest seq)
     * wins. This is what the B-tree index does for the SQL query.
     */
    public static long binarySearch(List<Point> bySeq, Instant t) {
        int lo = 0;
        int hi = bySeq.size(); // invariant: everything before lo is <= t, everything from hi on is > t
        while (lo < hi) {
            int mid = (lo + hi) >>> 1; // no int overflow, unlike (lo + hi) / 2
            if (bySeq.get(mid).at().isAfter(t)) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return lo == 0 ? 0 : bySeq.get(lo - 1).balanceAfter();
    }

    /** A sorted map (red-black tree): time -> balance after the last entry at that time. */
    public static NavigableMap<Instant, Long> index(List<Point> bySeq) {
        NavigableMap<Instant, Long> byTime = new TreeMap<>();
        for (Point p : bySeq) {
            byTime.put(p.at(), p.balanceAfter()); // same instant: the later seq overwrites
        }
        return byTime;
    }

    /** O(log n): floorEntry = greatest key <= t. */
    public static long floor(NavigableMap<Instant, Long> byTime, Instant t) {
        Map.Entry<Instant, Long> e = byTime.floorEntry(t);
        return e == null ? 0 : e.getValue();
    }
}
