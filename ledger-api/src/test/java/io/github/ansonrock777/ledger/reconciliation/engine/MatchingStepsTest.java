package io.github.ansonrock777.ledger.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler.History;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler.Pair;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** M6.1, M6.3, M7.2: one test per step and per break type. */
class MatchingStepsTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 10);

    private static Result run(List<BankLine> lines, List<BookEntry> entries) {
        return Reconciler.reconcile(lines, entries, Settings.DEFAULTS);
    }

    // ---------- AMOUNT_DATE ----------

    @Test
    void amountDateMatchesADateShiftedByTwoDays() {
        Result r = run(
                List.of(new BankLine(1, D, 7_000, "NEFT 99")), List.of(new BookEntry(10, D.minusDays(2), 7_000, "X")));
        assertThat(r.matches()).containsExactly(new Match(Rule.AMOUNT_DATE, false, 1, List.of(10L)));
        assertThat(r.breaks()).isEmpty();
    }

    @Test
    void amountDateDoesNotGuessBetweenTwoCandidates() {
        Result r = run(
                List.of(new BankLine(1, D, 7_000, "")),
                List.of(new BookEntry(10, D.minusDays(1), 7_000, ""), new BookEntry(11, D.plusDays(1), 7_000, "")));
        assertThat(r.matches()).isEmpty();
        assertThat(r.breaks())
                .containsExactlyInAnyOrder(
                        new Break(BreakType.MISSING_IN_LEDGER, 1L, null),
                        new Break(BreakType.MISSING_AT_BANK, null, 10L),
                        new Break(BreakType.MISSING_AT_BANK, null, 11L));
    }

    @Test
    void amountDateNeedsUniquenessOnBothSides() {
        // Two lines want the same single entry: neither gets it.
        Result r = run(
                List.of(new BankLine(1, D, 7_000, ""), new BankLine(2, D.plusDays(1), 7_000, "")),
                List.of(new BookEntry(10, D, 7_000, "")));
        assertThat(r.matches()).isEmpty();
    }

    @Test
    void amountDateRespectsTheWindow() {
        Result r = run(List.of(new BankLine(1, D, 7_000, "")), List.of(new BookEntry(10, D.minusDays(4), 7_000, "")));
        assertThat(r.matches()).isEmpty();
    }

    // ---------- FUZZY_REF ----------

    @Test
    void swappedDigitsBecomeASuggestionWhenTheAmountAgrees() {
        Result r = run(
                List.of(new BankLine(1, D, 5_000, "INV-1032")),
                List.of(new BookEntry(10, D.minusDays(10), 5_000, "INV-1023"))); // outside the date window
        assertThat(r.matches()).containsExactly(new Match(Rule.FUZZY_REF, true, 1, List.of(10L)));
    }

    @Test
    void oneCharacterApartIsNotEnoughWithoutTheSameAmount() {
        // INV-1023 has its exact partner; the INV-1024 line must not be paired with anything else.
        Result r = run(
                List.of(new BankLine(1, D, 5_000, "INV-1023"), new BankLine(2, D.minusDays(9), 5_100, "INV-1024")),
                List.of(
                        new BookEntry(10, D, 5_000, "INV-1023"),
                        new BookEntry(11, D.minusDays(20), 5_200, "INV-1024X")));
        assertThat(r.matches()).containsExactly(new Match(Rule.EXACT, false, 1, List.of(10L)));
        assertThat(r.breaks()).contains(new Break(BreakType.MISSING_IN_LEDGER, 2L, null));
    }

    @Test
    void shortReferencesAndRejectedPairsAreNeverSuggested() {
        Result shortRefs =
                run(List.of(new BankLine(1, D, 5_000, "A1")), List.of(new BookEntry(10, D.minusDays(9), 5_000, "B2")));
        assertThat(shortRefs.matches()).isEmpty();

        History rejected = new History(Set.of(new Pair(1, 10)), List.of());
        Result r = Reconciler.reconcile(
                List.of(new BankLine(1, D, 5_000, "INV-1032")),
                List.of(new BookEntry(10, D.minusDays(10), 5_000, "INV-1023")),
                Settings.DEFAULTS,
                rejected);
        assertThat(r.matches()).isEmpty();
    }

    @Test
    void aTypoInsideTheDateWindowIsStillOnlyASuggestion() {
        // Same amount, same day, references two digits apart: likely a typo, but INV-1023 and INV-1032
        // could be two payments. A human decides; AMOUNT_DATE must not confirm it by itself.
        Result r =
                run(List.of(new BankLine(1, D, 5_000, "INV-1032")), List.of(new BookEntry(10, D, 5_000, "INV-1023")));
        assertThat(r.matches()).containsExactly(new Match(Rule.FUZZY_REF, true, 1, List.of(10L)));
    }

    @Test
    void aSimilarReferenceOutsideTheDateWindowDoesNotHideTheSuggestion() {
        Result r = run(
                List.of(new BankLine(1, D, 25_000, "INV-1032")),
                List.of(
                        new BookEntry(10, D, 25_000, "INV-1023"),
                        new BookEntry(11, D.plusDays(6), 25_000, "INV-1031")));
        assertThat(r.matches()).containsExactly(new Match(Rule.FUZZY_REF, true, 1, List.of(10L)));
    }

    /** The worked example of the project guide, section 9.3: eight bank lines, nine entries. */
    @Test
    void theGuidesWorkedExample() {
        LocalDate day = LocalDate.of(2027, 1, 1).minusDays(1); // day.plusDays(n) = "Day n"
        Result r = run(
                List.of(
                        new BankLine(1, day.plusDays(3), 1_000, "INV-1001"),
                        new BankLine(2, day.plusDays(6), 750, "NEFT 8841"),
                        new BankLine(3, day.plusDays(5), 250, "INV-1032"),
                        new BankLine(4, day.plusDays(6), -300, "PAY-77"),
                        new BankLine(5, day.plusDays(9), 1_500, "BULK 2000"),
                        new BankLine(6, day.plusDays(12), 900, "INV-9000"),
                        new BankLine(7, day.plusDays(3), 1_000, "INV-1001"),
                        new BankLine(8, day.plusDays(11), 230, "INV-4001")),
                List.of(
                        new BookEntry(1, day.plusDays(3), 1_000, "INV-1001"),
                        new BookEntry(2, day.plusDays(4), 750, "INV-1002"),
                        new BookEntry(3, day.plusDays(5), 250, "INV-1023"),
                        new BookEntry(4, day.plusDays(6), -300, "PAY-77"),
                        new BookEntry(5, day.plusDays(8), 500, "INV-2001"),
                        new BookEntry(6, day.plusDays(8), 400, "INV-2002"),
                        new BookEntry(7, day.plusDays(9), 600, "INV-2003"),
                        new BookEntry(8, day.plusDays(10), 800, "INV-3001"),
                        new BookEntry(9, day.plusDays(11), 210, "INV-4001")));
        assertThat(r.matches())
                .containsExactlyInAnyOrder(
                        new Match(Rule.EXACT, false, 1, List.of(1L)),
                        new Match(Rule.EXACT, false, 4, List.of(4L)),
                        new Match(Rule.AMOUNT_DATE, false, 2, List.of(2L)),
                        new Match(Rule.FUZZY_REF, true, 3, List.of(3L)),
                        new Match(Rule.GROUP, false, 5, List.of(5L, 6L, 7L)));
        assertThat(r.breaks())
                .containsExactlyInAnyOrder(
                        new Break(BreakType.MISSING_AT_BANK, null, 8L),
                        new Break(BreakType.MISSING_IN_LEDGER, 6L, null),
                        new Break(BreakType.DUPLICATE_BANK_LINE, 7L, null),
                        new Break(BreakType.AMOUNT_MISMATCH, 8L, 9L));
    }

    // ---------- GROUP ----------

    @Test
    void aGroupIsNotConfirmedWhenMoreCandidatesExistThanAreChecked() {
        // Only the 20 closest entries are searched. 600 + 400 fits, but so does 700 + 300, and those two
        // are candidates 21 and 22: "the only group" would be a guess.
        List<BookEntry> entries = new java.util.ArrayList<>(
                List.of(new BookEntry(10, D, 60_000, "A"), new BookEntry(11, D, 40_000, "B")));
        for (int i = 0; i < 18; i++) {
            entries.add(new BookEntry(20 + i, D, 99_000 + i, "FILLER" + i));
        }
        BankLine line = new BankLine(1, D, 100_000, "BATCH");
        assertThat(run(List.of(line), entries).matches()) // exactly 20 candidates: all were checked
                .containsExactly(new Match(Rule.GROUP, false, 1, List.of(10L, 11L)));

        entries.add(new BookEntry(50, D.minusDays(3), 70_000, "C"));
        entries.add(new BookEntry(51, D.minusDays(3), 30_000, "D"));
        Result r = run(List.of(line), entries);
        assertThat(r.matches()).isEmpty();
        assertThat(r.breaks()).contains(new Break(BreakType.AMBIGUOUS_GROUP, 1L, null));
    }

    @Test
    void oneLinePaidAsThreeEntriesIsAGroupMatch() {
        Result r = run(
                List.of(new BankLine(1, D, 150_000, "BATCH")),
                List.of(
                        new BookEntry(10, D, 50_000, "A"),
                        new BookEntry(11, D, 40_000, "B"),
                        new BookEntry(12, D.minusDays(1), 60_000, "C"),
                        new BookEntry(13, D, 99_999, "D"),
                        new BookEntry(14, D, -50_000, "OUT"))); // a withdrawal never joins a deposit group
        assertThat(r.matches()).containsExactly(new Match(Rule.GROUP, false, 1, List.of(10L, 11L, 12L)));
    }

    @Test
    void twoPossibleGroupsAreAnAmbiguousGroupBreak() {
        Result r = run(
                List.of(new BankLine(1, D, 150_000, "BATCH")),
                List.of(
                        new BookEntry(10, D, 50_000, "A"),
                        new BookEntry(11, D, 100_000, "B"),
                        new BookEntry(12, D, 70_000, "C"),
                        new BookEntry(13, D, 80_000, "D")));
        assertThat(r.matches()).isEmpty();
        assertThat(r.breaks()).contains(new Break(BreakType.AMBIGUOUS_GROUP, 1L, null));
        assertThat(r.breaks()).noneMatch(b -> b.type() == BreakType.MISSING_IN_LEDGER);
    }

    // ---------- the five break types ----------

    @Test
    void missingInLedger() {
        assertThat(run(List.of(new BankLine(1, D, 123, "LOST")), List.of()).breaks())
                .containsExactly(new Break(BreakType.MISSING_IN_LEDGER, 1L, null));
    }

    @Test
    void missingAtBank() {
        assertThat(run(List.of(), List.of(new BookEntry(10, D, 123, "LOST"))).breaks())
                .containsExactly(new Break(BreakType.MISSING_AT_BANK, null, 10L));
    }

    @Test
    void amountMismatchIsOneBreakNotTwoMissingItems() {
        Result r = run(
                List.of(new BankLine(1, D, 10_000, "INV-77")),
                List.of(new BookEntry(10, D.minusDays(30), 11_000, "inv 77")));
        assertThat(r.breaks()).containsExactly(new Break(BreakType.AMOUNT_MISMATCH, 1L, 10L));
    }

    @Test
    void duplicateBankLine() {
        BankLine first = new BankLine(1, D, 9_000, "INV-5");
        BankLine copy = new BankLine(2, D, 9_000, "INV-5");
        // The copy must not grab another 9,000 entry by amount and date.
        Result r = run(
                List.of(first, copy),
                List.of(new BookEntry(10, D, 9_000, "INV-5"), new BookEntry(11, D, 9_000, "OTHER")));
        assertThat(r.matches()).containsExactly(new Match(Rule.EXACT, false, 1, List.of(10L)));
        assertThat(r.breaks())
                .containsExactlyInAnyOrder(
                        new Break(BreakType.DUPLICATE_BANK_LINE, 2L, null),
                        new Break(BreakType.MISSING_AT_BANK, null, 11L));

        // Also a copy of a line matched in an EARLIER run.
        Result later = Reconciler.reconcile(
                List.of(copy), List.of(), Settings.DEFAULTS, new History(Set.of(), List.of(first)));
        assertThat(later.breaks()).containsExactly(new Break(BreakType.DUPLICATE_BANK_LINE, 2L, null));
    }

    @Test
    void ambiguousGroup() {
        twoPossibleGroupsAreAnAmbiguousGroupBreak();
    }
}
