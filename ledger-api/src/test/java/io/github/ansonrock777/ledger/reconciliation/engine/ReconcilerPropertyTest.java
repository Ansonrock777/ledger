package io.github.ansonrock777.ledger.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/**
 * BUILD-PROMPT 9.3 matcher properties on random input: the output partitions the input, nothing
 * is used twice, every match balances, and the result does not depend on input order.
 */
class ReconcilerPropertyTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 1);
    private static final String[] REFS = {"INV-1023", "INV-1032", "INV1023", "INV-1024", "ATM 5", "", "SAL-77", "SAL77X"
    };
    private static final long[] AMOUNTS = {500, 400, 600, 1_000, 1_500, 900, -500, -1_000, 2_500};

    record Input(List<BankLine> lines, List<BookEntry> entries) {}

    private static Input input(RandomGenerator r) {
        List<BankLine> lines = new ArrayList<>();
        List<BookEntry> entries = new ArrayList<>();
        int n = r.nextInt(0, 12);
        int m = r.nextInt(0, 14);
        for (int i = 0; i < n; i++) {
            lines.add(new BankLine(
                    i + 1,
                    D.plusDays(r.nextInt(0, 8)),
                    AMOUNTS[r.nextInt(AMOUNTS.length)],
                    REFS[r.nextInt(REFS.length)]));
        }
        for (int i = 0; i < m; i++) {
            entries.add(new BookEntry(
                    100 + i,
                    D.plusDays(r.nextInt(0, 8)),
                    AMOUNTS[r.nextInt(AMOUNTS.length)],
                    REFS[r.nextInt(REFS.length)]));
        }
        return new Input(lines, entries);
    }

    @Test
    void outputPartitionsTheInputAndEveryMatchBalances() {
        PropertyCheck.forAll("matcher partition", ReconcilerPropertyTest::input, in -> {
            Result r = Reconciler.reconcile(in.lines(), in.entries(), Settings.DEFAULTS);
            Map<Long, Integer> lineUses = new HashMap<>();
            Map<Long, Integer> entryUses = new HashMap<>();
            Map<Long, Long> lineAmount = new HashMap<>();
            Map<Long, Long> entryAmount = new HashMap<>();
            in.lines().forEach(l -> lineAmount.put(l.id(), l.amount()));
            in.entries().forEach(e -> entryAmount.put(e.id(), e.amount()));
            for (Match m : r.matches()) {
                lineUses.merge(m.lineId(), 1, Integer::sum);
                m.entryIds().forEach(e -> entryUses.merge(e, 1, Integer::sum));
                long sum = m.entryIds().stream().mapToLong(entryAmount::get).sum();
                assertThat(sum).as("match %s balances", m).isEqualTo(lineAmount.get(m.lineId()));
                assertThat(m.suggested()).isEqualTo(m.rule() == Rule.FUZZY_REF);
            }
            for (Break b : r.breaks()) {
                if (b.lineId() != null) {
                    lineUses.merge(b.lineId(), 1, Integer::sum);
                }
                if (b.entryId() != null) {
                    entryUses.merge(b.entryId(), 1, Integer::sum);
                }
            }
            assertThat(lineUses.keySet()).as("every line accounted for").isEqualTo(lineAmount.keySet());
            assertThat(lineUses.values()).as("no line used twice").allMatch(n -> n == 1);
            assertThat(entryUses.keySet()).as("every entry accounted for").isEqualTo(entryAmount.keySet());
            assertThat(entryUses.values()).as("no entry used twice").allMatch(n -> n == 1);
        });
    }

    @Test
    void resultDoesNotDependOnInputOrder() {
        PropertyCheck.forAll(
                "matcher determinism",
                r -> {
                    Input in = input(r);
                    List<BankLine> lines = new ArrayList<>(in.lines());
                    List<BookEntry> entries = new ArrayList<>(in.entries());
                    Collections.shuffle(lines, java.util.Random.from(r));
                    Collections.shuffle(entries, java.util.Random.from(r));
                    return new Input[] {in, new Input(lines, entries)};
                },
                pair -> assertThat(Reconciler.reconcile(pair[1].lines(), pair[1].entries(), Settings.DEFAULTS))
                        .isEqualTo(Reconciler.reconcile(pair[0].lines(), pair[0].entries(), Settings.DEFAULTS)));
    }
}
