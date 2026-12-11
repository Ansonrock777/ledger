package io.github.ansonrock777.ledger.statement;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** The generated statement passes the same strict upload checks as a real bank file. */
class GeneratedStatementTest {

    @Test
    void generatedCsvIsAValidStatement() {
        var scenario = ScenarioGenerator.generate(42, LocalDate.of(2026, 12, 11));
        StatementCsv.Parsed parsed =
                StatementCsv.parse(ScenarioGenerator.csv(scenario).getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.rows()).hasSize(scenario.lines().size());
    }
}
