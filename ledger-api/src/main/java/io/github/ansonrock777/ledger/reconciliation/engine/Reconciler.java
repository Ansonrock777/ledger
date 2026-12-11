package io.github.ansonrock777.ledger.reconciliation.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The reconciliation engine (BUILD-PROMPT 9.3): a pure function from unmatched bank lines and
 * unmatched book entries to matches and breaks. No clock, no randomness, no database: the same
 * input always gives the same output, so a re-run decides exactly what the first run decided.
 *
 * <p>Steps run surest first; each sees only what the earlier steps left over. Every line and
 * every entry is used at most once.
 */
public final class Reconciler {

    private Reconciler() {}

    public static Result reconcile(List<BankLine> lines, List<BookEntry> entries, Settings settings) {
        return new Run(lines, entries, settings).run();
    }

    /** The working state of one reconciliation: what is still unmatched, in id order. */
    private static final class Run {

        private final TreeMap<Long, BankLine> lines = new TreeMap<>();
        private final TreeMap<Long, BookEntry> entries = new TreeMap<>();
        private final Settings settings;
        private final List<Match> matches = new ArrayList<>();
        private final List<Break> breaks = new ArrayList<>();

        Run(List<BankLine> lines, List<BookEntry> entries, Settings settings) {
            for (BankLine l : lines) {
                if (this.lines.put(l.id(), l) != null) {
                    throw new IllegalArgumentException("bank line %d given twice".formatted(l.id()));
                }
            }
            for (BookEntry e : entries) {
                if (this.entries.put(e.id(), e) != null) {
                    throw new IllegalArgumentException("book entry %d given twice".formatted(e.id()));
                }
            }
            this.settings = settings;
        }

        Result run() {
            exact();
            return new Result(matches, breaks);
        }

        /**
         * Step 1, EXACT: same normalized reference and same amount. A hash map from (reference,
         * amount) to the waiting entries makes this O(n + m) instead of comparing every pair.
         * Several entries or lines with one key are paired one to one in id order; the extras go
         * on to the later steps, never silently dropped. Lines without a reference are skipped
         * (an empty reference is not evidence of anything).
         */
        private void exact() {
            record Key(String reference, long amount) {}
            Map<Key, Deque<BookEntry>> waiting = new HashMap<>();
            for (BookEntry e : entries.values()) {
                String ref = References.normalize(e.reference());
                if (!ref.isEmpty()) {
                    waiting.computeIfAbsent(new Key(ref, e.amount()), k -> new ArrayDeque<>())
                            .addLast(e);
                }
            }
            for (BankLine line : List.copyOf(lines.values())) {
                String ref = References.normalize(line.reference());
                if (ref.isEmpty()) {
                    continue;
                }
                Deque<BookEntry> candidates = waiting.get(new Key(ref, line.amount()));
                if (candidates != null && !candidates.isEmpty()) {
                    take(Rule.EXACT, false, line, List.of(candidates.pollFirst()));
                }
            }
        }

        /** Records a match and removes its line and entries from the pool. */
        private void take(Rule rule, boolean suggested, BankLine line, List<BookEntry> used) {
            lines.remove(line.id());
            used.forEach(e -> entries.remove(e.id()));
            matches.add(new Match(
                    rule, suggested, line.id(), used.stream().map(BookEntry::id).toList()));
        }
    }
}
