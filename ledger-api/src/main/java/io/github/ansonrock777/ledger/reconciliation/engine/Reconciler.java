package io.github.ansonrock777.ledger.reconciliation.engine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The reconciliation engine (BUILD-PROMPT 9.3): a pure function from unmatched bank lines and
 * unmatched book entries to matches and breaks. No clock, no randomness, no database: the same
 * input always gives the same output, so a re-run decides exactly what the first run decided.
 *
 * <p>Steps run surest first; each sees only what the earlier steps left over. Every line and
 * every entry is used at most once, and every input line and entry ends up in exactly one place:
 * a match, a break, or (entries only) untouched by an AMBIGUOUS_GROUP break and then
 * MISSING_AT_BANK. Nothing is silently dropped.
 */
public final class Reconciler {

    /** A line and an entry a human already said do NOT belong together. */
    public record Pair(long lineId, long entryId) {}

    /**
     * What earlier runs decided: rejected pairs are never proposed again; lines already matched
     * (in any statement) let us recognise a second copy of the same bank line.
     */
    public record History(Set<Pair> rejected, List<BankLine> matchedLines) {

        public static final History NONE = new History(Set.of(), List.of());

        public History {
            rejected = Set.copyOf(rejected);
            matchedLines = List.copyOf(matchedLines);
        }
    }

    private Reconciler() {}

    public static Result reconcile(List<BankLine> lines, List<BookEntry> entries, Settings settings) {
        return reconcile(lines, entries, settings, History.NONE);
    }

    public static Result reconcile(List<BankLine> lines, List<BookEntry> entries, Settings settings, History history) {
        return new Run(lines, entries, settings, history).run();
    }

    /** The working state of one reconciliation: what is still unmatched, in id order. */
    private static final class Run {

        private final TreeMap<Long, BankLine> lines = new TreeMap<>();
        private final TreeMap<Long, BookEntry> entries = new TreeMap<>();
        private final Settings settings;
        private final History history;
        private final List<Match> matches = new ArrayList<>();
        private final List<Break> breaks = new ArrayList<>();
        /** (reference, amount, date) of every line matched so far, for duplicate detection. */
        private final Set<LineKey> matchedLineKeys = new HashSet<>();

        record LineKey(String reference, long amount, LocalDate date) {

            static LineKey of(BankLine l) {
                return new LineKey(References.normalize(l.reference()), l.amount(), l.valueDate());
            }
        }

        Run(List<BankLine> lines, List<BookEntry> entries, Settings settings, History history) {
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
            this.history = history;
            history.matchedLines().forEach(l -> matchedLineKeys.add(LineKey.of(l)));
        }

        Result run() {
            exact();
            duplicates();
            amountDate();
            fuzzyReference();
            group();
            leftovers();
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

        /**
         * Before any guessing step: a line with the same reference, amount and date as a line
         * already matched (now or in an earlier run) is a second copy of it, DUPLICATE_BANK_LINE.
         * Done here, not at the end, so a later step cannot pair the copy with some other entry
         * that merely has the same amount.
         */
        private void duplicates() {
            for (BankLine line : List.copyOf(lines.values())) {
                LineKey key = LineKey.of(line);
                if (!key.reference().isEmpty() && matchedLineKeys.contains(key)) {
                    lines.remove(line.id());
                    breaks.add(new Break(BreakType.DUPLICATE_BANK_LINE, line.id(), null));
                }
            }
        }

        /**
         * Step 2, AMOUNT_DATE: same amount, dates at most N days apart, and the pair is the ONLY
         * candidate for each other. Sort + two pointers: both lists sorted by (amount, date); for
         * each line the window of fitting entries starts at {@code lo}, which only ever moves
         * forward, so the walk is O(n + m) after the O(n log n) sorts. If either side has more
         * than one candidate, do not guess: leave both for later steps.
         */
        private void amountDate() {
            Comparator<BankLine> byAmountDate = Comparator.comparingLong(BankLine::amount)
                    .thenComparing(BankLine::valueDate)
                    .thenComparingLong(BankLine::id);
            Comparator<BookEntry> entryByAmountDate = Comparator.comparingLong(BookEntry::amount)
                    .thenComparing(BookEntry::date)
                    .thenComparingLong(BookEntry::id);
            List<BankLine> ls = lines.values().stream().sorted(byAmountDate).toList();
            List<BookEntry> es =
                    entries.values().stream().sorted(entryByAmountDate).toList();
            int window = settings.dateWindowDays();

            Map<Long, List<BookEntry>> candidates = new HashMap<>();
            Map<Long, Integer> timesChosen = new HashMap<>();
            int lo = 0;
            for (BankLine line : ls) {
                LocalDate earliest = line.valueDate().minusDays(window);
                // Skip entries that are too small, or the same amount but too early. Lines come in
                // (amount, date) order, so an entry skipped here is too early for every later line too.
                while (lo < es.size()
                        && (es.get(lo).amount() < line.amount()
                                || (es.get(lo).amount() == line.amount()
                                        && es.get(lo).date().isBefore(earliest)))) {
                    lo++;
                }
                List<BookEntry> fits = new ArrayList<>();
                LocalDate latest = line.valueDate().plusDays(window);
                for (int hi = lo;
                        hi < es.size()
                                && es.get(hi).amount() == line.amount()
                                && !es.get(hi).date().isAfter(latest);
                        hi++) {
                    if (!rejected(line, es.get(hi))) {
                        fits.add(es.get(hi));
                    }
                }
                candidates.put(line.id(), fits);
                fits.forEach(e -> timesChosen.merge(e.id(), 1, Integer::sum));
            }
            for (BankLine line : List.copyOf(lines.values())) {
                List<BookEntry> fits = candidates.get(line.id());
                if (fits.size() == 1 && timesChosen.get(fits.getFirst().id()) == 1) {
                    // Nearly equal references ("INV-1023", "INV-1024") are a typo or two payments: a human
                    // decides. Suggested here, because step 3 has no date window and could find a second
                    // candidate further away, and then suggest nothing.
                    boolean typo = likelyTypo(line.reference(), fits.getFirst().reference());
                    take(typo ? Rule.FUZZY_REF : Rule.AMOUNT_DATE, typo, line, fits);
                }
            }
        }

        /**
         * Step 3, FUZZY_REF: a likely typo in the reference. Only compares inside one amount bucket
         * (a hash map by amount), never everything with everything: "INV-1023" and "INV-1024" are
         * one character apart but different payments unless the amount agrees too. A SUGGESTION
         * only; a human confirms or rejects. Unique on both sides, like AMOUNT_DATE.
         */
        private void fuzzyReference() {
            Map<Long, List<BookEntry>> byAmount = new HashMap<>();
            entries.values()
                    .forEach(e -> byAmount.computeIfAbsent(e.amount(), k -> new ArrayList<>())
                            .add(e));
            Map<Long, List<BookEntry>> candidates = new HashMap<>();
            Map<Long, Integer> timesChosen = new HashMap<>();
            for (BankLine line : lines.values()) {
                List<BookEntry> fits = new ArrayList<>();
                for (BookEntry e : byAmount.getOrDefault(line.amount(), List.of())) {
                    if (likelyTypo(line.reference(), e.reference()) && !rejected(line, e)) {
                        fits.add(e);
                    }
                }
                candidates.put(line.id(), fits);
                fits.forEach(e -> timesChosen.merge(e.id(), 1, Integer::sum));
            }
            for (BankLine line : List.copyOf(lines.values())) {
                List<BookEntry> fits = candidates.get(line.id());
                if (fits.size() == 1 && timesChosen.get(fits.getFirst().id()) == 1) {
                    take(Rule.FUZZY_REF, true, line, fits);
                }
            }
        }

        /**
         * Distance 1..maxEditDistance after normalization, and short references need to be long
         * enough for that to mean anything: the longer one has at least 3 characters per edit
         * ("A1" vs "B2" is distance 2 but shares nothing).
         */
        private boolean likelyTypo(String lineReference, String entryReference) {
            String a = References.normalize(lineReference);
            String b = References.normalize(entryReference);
            if (a.isEmpty() || b.isEmpty() || Math.abs(a.length() - b.length()) > settings.maxEditDistance()) {
                return false; // the length gap alone already exceeds the limit
            }
            int d = EditDistance.rolling(a, b);
            return d >= 1 && d <= settings.maxEditDistance() && Math.max(a.length(), b.length()) >= 3 * d;
        }

        /**
         * Step 4, GROUP: one bank line paid as several entries (500 + 400 + 600 = 1500). Candidates:
         * same direction, smaller than the line, within the date window, at most
         * maxGroupCandidates of them (the closest in date). Exactly one group that sums to the line:
         * match. Two or more, or one while some candidates were left out of the search (another group
         * may hide there): do not guess, AMBIGUOUS_GROUP.
         */
        private void group() {
            for (BankLine line : List.copyOf(lines.values())) {
                long target = Math.abs(line.amount());
                List<BookEntry> fitting = entries.values().stream()
                        .filter(e -> Long.signum(e.amount()) == Long.signum(line.amount()))
                        .filter(e -> Math.abs(e.amount()) < target)
                        .filter(e -> daysApart(e.date(), line.valueDate()) <= settings.dateWindowDays())
                        .filter(e -> !rejected(line, e))
                        .sorted(Comparator.comparingLong((BookEntry e) -> daysApart(e.date(), line.valueDate()))
                                .thenComparingLong(BookEntry::id))
                        .toList();
                List<BookEntry> pool =
                        fitting.stream().limit(settings.maxGroupCandidates()).toList();
                if (pool.size() < 2) {
                    continue;
                }
                long[] amounts =
                        pool.stream().mapToLong(e -> Math.abs(e.amount())).toArray();
                List<List<Integer>> groups = SubsetSum.find(amounts, target, 2, settings.maxGroupSize(), 2);
                if (groups.size() == 1 && pool.size() == fitting.size()) {
                    take(
                            Rule.GROUP,
                            false,
                            line,
                            groups.getFirst().stream()
                                    .map(pool::get)
                                    .sorted(Comparator.comparingLong(BookEntry::id))
                                    .toList());
                } else if (!groups.isEmpty()) {
                    lines.remove(line.id());
                    breaks.add(new Break(BreakType.AMBIGUOUS_GROUP, line.id(), null));
                }
            }
        }

        /**
         * Step 5: what is left. Same reference but a different amount: AMOUNT_MISMATCH (checked
         * first, so the pair is not reported as two unrelated missing items). Then every line left
         * is MISSING_IN_LEDGER and every entry left is MISSING_AT_BANK.
         */
        private void leftovers() {
            Map<String, Deque<BookEntry>> byReference = new HashMap<>();
            for (BookEntry e : entries.values()) {
                String ref = References.normalize(e.reference());
                if (!ref.isEmpty()) {
                    byReference.computeIfAbsent(ref, k -> new ArrayDeque<>()).addLast(e);
                }
            }
            for (BankLine line : List.copyOf(lines.values())) {
                Deque<BookEntry> same = byReference.get(References.normalize(line.reference()));
                if (same != null && !same.isEmpty()) {
                    BookEntry e = same.pollFirst();
                    lines.remove(line.id());
                    entries.remove(e.id());
                    breaks.add(new Break(BreakType.AMOUNT_MISMATCH, line.id(), e.id()));
                }
            }
            lines.keySet().forEach(id -> breaks.add(new Break(BreakType.MISSING_IN_LEDGER, id, null)));
            entries.keySet().forEach(id -> breaks.add(new Break(BreakType.MISSING_AT_BANK, null, id)));
            lines.clear();
            entries.clear();
        }

        private boolean rejected(BankLine line, BookEntry entry) {
            return history.rejected().contains(new Pair(line.id(), entry.id()));
        }

        private static long daysApart(LocalDate a, LocalDate b) {
            return Math.abs(ChronoUnit.DAYS.between(a, b));
        }

        /** Records a match and removes its line and entries from the pool. */
        private void take(Rule rule, boolean suggested, BankLine line, List<BookEntry> used) {
            lines.remove(line.id());
            used.forEach(e -> entries.remove(e.id()));
            matches.add(new Match(
                    rule, suggested, line.id(), used.stream().map(BookEntry::id).toList()));
            matchedLineKeys.add(LineKey.of(line));
        }
    }
}
