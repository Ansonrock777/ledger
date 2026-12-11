package io.github.ansonrock777.ledger.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.ExpectedBreak;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.ExpectedMatch;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.Scenario;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioLoader;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/**
 * T8 (BUILD-PROMPT 6.3, 9.3): a statement with 5 planted problems. All five are found, every good
 * case matches the way the ground truth says, and nothing is matched wrongly.
 *
 * <p>The extra property gives this class its OWN Spring context and so its own empty database: the
 * ground truth is compared exactly, which the shared test database (full of other tests' unmatched
 * deposits) would not allow.
 */
@IntegrationTest
@TestPropertySource(properties = "ledger.test.database=t8-isolated")
class T8ReconciliationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    ScenarioLoader loader;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Test
    void T8_aStatementWithFivePlantedProblems() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        Scenario scenario = ScenarioGenerator.generate(Long.getLong("t8.seed", 20_261_211L), today);
        // The generated files, kept for inspection: target/t8/statement.csv and ground-truth.json.
        Path dir = Files.createDirectories(Path.of("target", "t8"));
        Files.writeString(dir.resolve("statement.csv"), ScenarioGenerator.csv(scenario));
        Files.writeString(dir.resolve("ground-truth.json"), json.writeValueAsString(scenario));

        Map<String, Long> entryIdByKey =
                loader.postLedger(scenario, fixtures.newUserAccount(), fixtures.staffUserId(), "t8");
        Map<Long, String> keyByEntryId =
                entryIdByKey.entrySet().stream().collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey));

        String body = mvc.perform(multipart("/statements")
                        .file(new MockMultipartFile(
                                "file",
                                "t8.csv",
                                "text/csv",
                                ScenarioGenerator.csv(scenario).getBytes(StandardCharsets.UTF_8)))
                        .with(fixtures.asStaff()))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long statementId = json.readTree(body).get("id").asLong();
        mvc.perform(post("/reconciliations")
                        .with(fixtures.asStaff())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statementId\": %d}".formatted(statementId)))
                .andExpect(status().isCreated());

        List<ExpectedMatch> actualMatches = jdbc.sql("""
                        SELECT m.rule, m.status, l.bank_line_id, array_agg(me.entry_id ORDER BY me.entry_id) AS entries
                        FROM matches m
                        JOIN statement_lines l ON l.id = m.statement_line_id
                        JOIN match_entries me ON me.match_id = m.id
                        WHERE l.statement_id = :s
                        GROUP BY m.id, l.bank_line_id
                        """)
                .param("s", statementId)
                .query((rs, n) -> new ExpectedMatch(
                        rs.getString("rule"),
                        rs.getString("status").equals("SUGGESTED"),
                        rs.getString("bank_line_id"),
                        List.of((Long[]) rs.getArray("entries").getArray()).stream()
                                .map(keyByEntryId::get)
                                .sorted()
                                .toList()))
                .list();
        List<ExpectedBreak> actualBreaks = jdbc.sql("""
                        SELECT b.type, l.bank_line_id, b.entry_id
                        FROM breaks b LEFT JOIN statement_lines l ON l.id = b.statement_line_id
                        """)
                .query((rs, n) -> new ExpectedBreak(
                        rs.getString("type"),
                        rs.getString("bank_line_id"),
                        rs.getObject("entry_id") == null ? null : keyByEntryId.get(rs.getLong("entry_id"))))
                .list();

        // No wrong matches, no missing ones: exactly the ground truth.
        assertThat(actualMatches).containsExactlyInAnyOrderElementsOf(sortedKeys(scenario.matches()));
        assertThat(actualBreaks).containsExactlyInAnyOrderElementsOf(scenario.breaks());
        // And, spelled out, each of the five planted problem types was found.
        assertThat(actualBreaks.stream().map(ExpectedBreak::type).distinct())
                .containsExactlyInAnyOrder(
                        "MISSING_IN_LEDGER",
                        "MISSING_AT_BANK",
                        "AMOUNT_MISMATCH",
                        "DUPLICATE_BANK_LINE",
                        "AMBIGUOUS_GROUP");
        assertThat(entryIdByKey).hasSize(scenario.entries().size());
    }

    private static List<ExpectedMatch> sortedKeys(List<ExpectedMatch> matches) {
        return matches.stream()
                .map(m -> new ExpectedMatch(
                        m.rule(),
                        m.suggested(),
                        m.bankLineId(),
                        m.entryKeys().stream().sorted().toList()))
                .toList();
    }
}
