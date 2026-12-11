package io.github.ansonrock777.ledger.reconciliation.demo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.ExpectedBreak;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.ExpectedMatch;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.PlannedEntry;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.PlannedLine;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.Scenario;
import io.github.ansonrock777.ledger.reconciliation.engine.BankLine;
import io.github.ansonrock777.ledger.reconciliation.engine.BookEntry;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler;
import io.github.ansonrock777.ledger.reconciliation.engine.Result;
import io.github.ansonrock777.ledger.reconciliation.engine.Settings;
import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The generator is deterministic, and for ANY seed the pure engine reproduces its ground truth
 * exactly (T8 checks one seed end to end through the database; this checks many, fast).
 */
class ScenarioGeneratorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 11);

    @Test
    void sameSeedSameScenarioDifferentSeedDifferentAmounts() {
        assertThat(ScenarioGenerator.generate(7, DAY)).isEqualTo(ScenarioGenerator.generate(7, DAY));
        assertThat(ScenarioGenerator.csv(ScenarioGenerator.generate(7, DAY)))
                .isNotEqualTo(ScenarioGenerator.csv(ScenarioGenerator.generate(8, DAY)));
    }

    @Test
    void theEngineReproducesTheGroundTruthForAnySeed() {
        PropertyCheck.forAll(
                "engine = ground truth",
                Long.getLong(
                        "prop.seed",
                        java.util.random.RandomGenerator.getDefault().nextLong()),
                Integer.getInteger("prop.tries", 200),
                r -> ScenarioGenerator.generate(r.nextLong(1, Long.MAX_VALUE), DAY),
                ScenarioGeneratorTest::check);
    }

    private static void check(Scenario s) {
        // Ids in file/posting order, like the database would give them.
        List<BankLine> lines = new ArrayList<>();
        Map<Long, String> lineIdToBankId = new HashMap<>();
        long id = 1;
        for (PlannedLine l : s.lines()) {
            lines.add(new BankLine(id, l.valueDate(), l.amountPaise(), l.reference()));
            lineIdToBankId.put(id++, l.bankLineId());
        }
        List<BookEntry> entries = new ArrayList<>();
        Map<Long, String> entryIdToKey = new HashMap<>();
        id = 1_000;
        for (PlannedEntry e : s.entries()) {
            long bankView = e.kind().equals("DEPOSIT") ? e.amountPaise() : -e.amountPaise();
            entries.add(new BookEntry(id, s.bookingDate(), bankView, e.bankReference()));
            entryIdToKey.put(id++, e.key());
        }

        Result r = Reconciler.reconcile(lines, entries, Settings.DEFAULTS);

        List<ExpectedMatch> matches = r.matches().stream()
                .map(m -> new ExpectedMatch(
                        m.rule().name(),
                        m.suggested(),
                        lineIdToBankId.get(m.lineId()),
                        m.entryIds().stream().map(entryIdToKey::get).sorted().toList()))
                .toList();
        List<ExpectedBreak> breaks = r.breaks().stream()
                .map(b -> new ExpectedBreak(
                        b.type().name(),
                        b.lineId() == null ? null : lineIdToBankId.get(b.lineId()),
                        b.entryId() == null ? null : entryIdToKey.get(b.entryId())))
                .toList();
        assertThat(matches)
                .containsExactlyInAnyOrderElementsOf(s.matches().stream()
                        .map(m -> new ExpectedMatch(
                                m.rule(),
                                m.suggested(),
                                m.bankLineId(),
                                m.entryKeys().stream().sorted().toList()))
                        .toList());
        assertThat(breaks).containsExactlyInAnyOrderElementsOf(s.breaks());
    }
}
