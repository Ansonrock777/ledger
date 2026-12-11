package io.github.ansonrock777.ledger.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M5.2: reference normalization and the EXACT step. */
class ExactMatchTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);

    @Test
    void normalizationKeepsOnlyUppercaseLettersAndDigits() {
        assertThat(References.normalize("inv-1023 ")).isEqualTo("INV1023");
        assertThat(References.normalize("INV 1023")).isEqualTo("INV1023");
        assertThat(References.normalize("I.N.V/10_23")).isEqualTo("INV1023");
        assertThat(References.normalize("  -- ")).isEmpty();
        assertThat(References.normalize(null)).isEmpty();
        assertThat(References.normalize("café")).isEqualTo("CAFÉ");
    }

    @Test
    void sameNormalizedReferenceAndSameAmountMatch() {
        Result r = Reconciler.reconcile(
                List.of(new BankLine(1, D, 150_000, "inv-1023"), new BankLine(2, D, 500, "INV-9")),
                List.of(new BookEntry(10, D, 150_000, "INV 1023"), new BookEntry(11, D, 501, "INV-9")),
                Settings.DEFAULTS);
        assertThat(r.matches()).containsExactly(new Match(Rule.EXACT, false, 1, List.of(10L)));
    }

    @Test
    void severalWithOneKeyArePairedOneToOneAndExtrasAreLeftForLaterSteps() {
        Result r = Reconciler.reconcile(
                List.of(new BankLine(1, D, 100, "A"), new BankLine(2, D, 100, "A"), new BankLine(3, D, 100, "A")),
                List.of(new BookEntry(10, D, 100, "A"), new BookEntry(11, D, 100, "A")),
                Settings.DEFAULTS);
        assertThat(r.matches())
                .containsExactly(
                        new Match(Rule.EXACT, false, 1, List.of(10L)), new Match(Rule.EXACT, false, 2, List.of(11L)));
    }

    @Test
    void emptyReferencesAndOppositeDirectionsNeverMatchExactly() {
        Result r = Reconciler.reconcile(
                List.of(new BankLine(1, D, 100, ""), new BankLine(2, D, -100, "A")),
                List.of(new BookEntry(10, D, 100, "--"), new BookEntry(11, D, 100, "A")),
                Settings.DEFAULTS);
        assertThat(r.matches()).isEmpty();
    }

    @Test
    void theSameInputInAnyOrderGivesTheSameResult() {
        List<BankLine> lines = List.of(new BankLine(1, D, 100, "A"), new BankLine(2, D, 100, "A"));
        List<BookEntry> entries = List.of(new BookEntry(10, D, 100, "A"), new BookEntry(11, D, 100, "A"));
        assertThat(Reconciler.reconcile(lines.reversed(), entries.reversed(), Settings.DEFAULTS))
                .isEqualTo(Reconciler.reconcile(lines, entries, Settings.DEFAULTS));
    }
}
