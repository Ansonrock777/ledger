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

    // ---------- GROUP ----------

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
