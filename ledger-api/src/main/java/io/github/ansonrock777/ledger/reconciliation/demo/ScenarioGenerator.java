package io.github.ansonrock777.ledger.reconciliation.demo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Seeded synthetic data for reconciliation (BUILD-PROMPT 9.3, M7.3): ledger deposits/withdrawals,
 * the bank statement that should go with them, the planted problems, and the ground truth (what a
 * correct engine must decide). Pure Java and deterministic: the same seed and date always give the
 * same scenario, so T8 and the demo can be repeated exactly.
 *
 * <p>Planted problems (all five must be found): MISSING_IN_LEDGER, MISSING_AT_BANK,
 * AMOUNT_MISMATCH, DUPLICATE_BANK_LINE, AMBIGUOUS_GROUP. Good cases that must match: clean exact
 * matches, a punctuation-only reference difference (EXACT after normalization), a value date 2 days
 * off (AMOUNT_DATE), a swapped-digit typo (FUZZY_REF suggestion), one unique group (GROUP).
 * Decoys that must NOT be matched wrongly: INV-1024 next to the INV-1023 typo, and one reference
 * used twice with different amounts.
 *
 * <p>The planted amounts are chosen by hand so that no 2-5 leftover entries add up to another
 * leftover line by accident; the random clean matches are all consumed by EXACT first.
 */
public final class ScenarioGenerator {

    /** A ledger movement to post: kind DEPOSIT or WITHDRAWAL, amount positive, booked "today". */
    public record PlannedEntry(String key, String kind, long amountPaise, String bankReference) {}

    /** A bank statement line; amount in the bank's view (plus = money in). */
    public record PlannedLine(
            String bankLineId, LocalDate valueDate, long amountPaise, String reference, String description) {}

    public record ExpectedMatch(String rule, boolean suggested, String bankLineId, List<String> entryKeys) {}

    /** One expected break; {@code bankLineId} or {@code entryKey} is null depending on the type. */
    public record ExpectedBreak(String type, String bankLineId, String entryKey) {}

    public record Scenario(
            long seed,
            LocalDate bookingDate,
            List<PlannedEntry> entries,
            List<PlannedLine> lines,
            List<ExpectedMatch> matches,
            List<ExpectedBreak> breaks) {}

    static final int CLEAN_MATCHES = 12;

    private ScenarioGenerator() {}

    public static Scenario generate(long seed, LocalDate bookingDate) {
        RandomGenerator random = RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
        String s = "%03d".formatted(Math.floorMod(seed, 1000)); // keeps references unique per seed
        String lineId = "B%d-".formatted(seed);
        List<PlannedEntry> entries = new ArrayList<>();
        List<PlannedLine> lines = new ArrayList<>();
        List<ExpectedMatch> matches = new ArrayList<>();
        List<ExpectedBreak> breaks = new ArrayList<>();
        Set<Long> used = new HashSet<>(List.of(
                50_000_000L,
                12_345L,
                77_777L,
                330_000L,
                329_500L,
                150_077L,
                50_017L,
                40_031L,
                60_029L,
                100_000L,
                30_000L,
                70_000L,
                210_000L,
                240_000L,
                123_456L,
                98_765L,
                1_234_567L));
        int[] n = {0};
        java.util.function.Supplier<String> nextLine = () -> lineId + "%03d".formatted(++n[0]);

        // Opening float, so the customer account can pay the withdrawals below. A clean match itself.
        entries.add(new PlannedEntry("FLOAT", "DEPOSIT", 50_000_000, "FLOAT-" + s));
        String floatLine = nextLine.get();
        lines.add(new PlannedLine(floatLine, bookingDate, 50_000_000, "FLOAT-" + s, "Opening deposit"));
        matches.add(new ExpectedMatch("EXACT", false, floatLine, List.of("FLOAT")));

        // Clean exact matches: random amounts, a few withdrawals, bank date same day or a day later.
        PlannedLine firstClean = null;
        for (int i = 1; i <= CLEAN_MATCHES; i++) {
            long amount;
            do {
                amount = random.nextLong(10_000, 2_000_000);
            } while (!used.add(amount));
            boolean withdrawal = i % 4 == 0;
            String key = "CLEAN%02d".formatted(i);
            String ref = (withdrawal ? "PAY-" : "INV-") + (5000 + i) + "-" + s;
            entries.add(new PlannedEntry(key, withdrawal ? "WITHDRAWAL" : "DEPOSIT", amount, ref));
            String id = nextLine.get();
            PlannedLine line = new PlannedLine(
                    id, bookingDate.plusDays(random.nextInt(0, 2)), withdrawal ? -amount : amount, ref, "Payment " + i);
            lines.add(line);
            matches.add(new ExpectedMatch("EXACT", false, id, List.of(key)));
            if (firstClean == null) {
                firstClean = line;
            }
        }

        // Good case: only punctuation and case differ -> EXACT after normalization.
        entries.add(new PlannedEntry("NORMALIZED", "DEPOSIT", 123_456, "INV-2048-" + s));
        String normalized = nextLine.get();
        lines.add(new PlannedLine(normalized, bookingDate, 123_456, "inv 2048 " + s, "Normalization"));
        matches.add(new ExpectedMatch("EXACT", false, normalized, List.of("NORMALIZED")));

        // Good case: bank uses its own reference and books 2 days later -> AMOUNT_DATE.
        entries.add(new PlannedEntry("SHIFTED", "DEPOSIT", 98_765, "DEP-778-" + s));
        String shifted = nextLine.get();
        lines.add(new PlannedLine(
                shifted, bookingDate.plusDays(2), 98_765, "NEFT UTR" + (100_000 + seed % 900_000), "Date shift"));
        matches.add(new ExpectedMatch("AMOUNT_DATE", false, shifted, List.of("SHIFTED")));

        // Decoy: INV-1024 has its exact partner, same amount as the typo below.
        entries.add(new PlannedEntry("DECOY1024", "DEPOSIT", 1_234_567, "INV-1024-" + s));
        String decoy = nextLine.get();
        lines.add(new PlannedLine(decoy, bookingDate, 1_234_567, "INV-1024-" + s, "Decoy"));
        matches.add(new ExpectedMatch("EXACT", false, decoy, List.of("DECOY1024")));

        // Good case: swapped digits (INV-1032 vs INV-1023, distance 2), bank date 5 days off, so
        // AMOUNT_DATE (3-day window) cannot take it -> FUZZY_REF suggestion for a human.
        entries.add(new PlannedEntry("TYPO", "DEPOSIT", 1_234_567, "INV-1023-" + s));
        String typo = nextLine.get();
        lines.add(new PlannedLine(typo, bookingDate.minusDays(5), 1_234_567, "INV-1032-" + s, "Typo"));
        matches.add(new ExpectedMatch("FUZZY_REF", true, typo, List.of("TYPO")));

        // Decoy: one reference, two amounts; each line must get the entry with ITS amount.
        entries.add(new PlannedEntry("SAL-A", "DEPOSIT", 210_000, "SAL-55-" + s));
        entries.add(new PlannedEntry("SAL-B", "DEPOSIT", 240_000, "SAL-55-" + s));
        String salB = nextLine.get();
        String salA = nextLine.get();
        lines.add(new PlannedLine(salB, bookingDate, 240_000, "SAL-55-" + s, "Same ref, second amount"));
        lines.add(new PlannedLine(salA, bookingDate, 210_000, "SAL-55-" + s, "Same ref, first amount"));
        matches.add(new ExpectedMatch("EXACT", false, salB, List.of("SAL-B")));
        matches.add(new ExpectedMatch("EXACT", false, salA, List.of("SAL-A")));

        // Good case: one bank line paid as three deposits, 50,017 + 40,031 + 60,029 = 150,077.
        entries.add(new PlannedEntry("PART1", "DEPOSIT", 50_017, "SPLIT-1-" + s));
        entries.add(new PlannedEntry("PART2", "DEPOSIT", 40_031, "SPLIT-2-" + s));
        entries.add(new PlannedEntry("PART3", "DEPOSIT", 60_029, "SPLIT-3-" + s));
        String group = nextLine.get();
        lines.add(new PlannedLine(group, bookingDate, 150_077, "BATCH-" + s, "One payout for three deposits"));
        matches.add(new ExpectedMatch("GROUP", false, group, List.of("PART1", "PART2", "PART3")));

        // Problem 1, MISSING_IN_LEDGER: the bank has it, we never booked it.
        String missing = nextLine.get();
        lines.add(new PlannedLine(missing, bookingDate, 12_345, "FEE-REFUND-" + s, "Not in the ledger"));
        breaks.add(new ExpectedBreak("MISSING_IN_LEDGER", missing, null));

        // Problem 2, MISSING_AT_BANK: we booked a withdrawal the bank never paid out.
        entries.add(new PlannedEntry("NOTPAID", "WITHDRAWAL", 77_777, "WD-9001-" + s));
        breaks.add(new ExpectedBreak("MISSING_AT_BANK", null, "NOTPAID"));

        // Problem 3, AMOUNT_MISMATCH: same reference, the bank received 5 rupees less (a fee).
        entries.add(new PlannedEntry("SHORT", "DEPOSIT", 330_000, "INV-3300-" + s));
        String mismatch = nextLine.get();
        lines.add(new PlannedLine(mismatch, bookingDate, 329_500, "INV-3300-" + s, "Fee deducted"));
        breaks.add(new ExpectedBreak("AMOUNT_MISMATCH", mismatch, "SHORT"));

        // Problem 4, DUPLICATE_BANK_LINE: the bank sent the first clean line twice.
        String copy = nextLine.get();
        lines.add(new PlannedLine(
                copy, firstClean.valueDate(), firstClean.amountPaise(), firstClean.reference(), "Sent twice"));
        breaks.add(new ExpectedBreak("DUPLICATE_BANK_LINE", copy, null));

        // Problem 5, AMBIGUOUS_GROUP: 100,000 = 30,000 + 70,000 with either of two 70,000s.
        entries.add(new PlannedEntry("AMB1", "DEPOSIT", 30_000, "AG-1-" + s));
        entries.add(new PlannedEntry("AMB2", "DEPOSIT", 70_000, "AG-2-" + s));
        entries.add(new PlannedEntry("AMB3", "DEPOSIT", 70_000, "AG-3-" + s));
        String ambiguous = nextLine.get();
        lines.add(new PlannedLine(ambiguous, bookingDate, 100_000, "BULK-" + s, "Which deposits?"));
        breaks.add(new ExpectedBreak("AMBIGUOUS_GROUP", ambiguous, null));
        // Not guessing has a consequence: the three candidates stay unmatched (MISSING_AT_BANK)
        // until a human decides which ones the bank line pays.
        breaks.add(new ExpectedBreak("MISSING_AT_BANK", null, "AMB1"));
        breaks.add(new ExpectedBreak("MISSING_AT_BANK", null, "AMB2"));
        breaks.add(new ExpectedBreak("MISSING_AT_BANK", null, "AMB3"));

        return new Scenario(seed, bookingDate, entries, lines, matches, breaks);
    }

    /** The statement CSV (BUILD-PROMPT 9.3 columns); text fields quoted, so commas are safe. */
    public static String csv(Scenario scenario) {
        StringBuilder out = new StringBuilder("bank_line_id,value_date,amount_paise,reference,description\n");
        for (PlannedLine l : scenario.lines()) {
            out.append("%s,%s,%d,%s,%s\n"
                    .formatted(
                            l.bankLineId(),
                            l.valueDate(),
                            l.amountPaise(),
                            quoted(l.reference()),
                            quoted(l.description())));
        }
        return out.toString();
    }

    private static String quoted(String text) {
        return '"' + text.replace("\"", "\"\"") + '"';
    }
}
