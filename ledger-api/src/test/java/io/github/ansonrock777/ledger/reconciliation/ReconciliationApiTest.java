package io.github.ansonrock777.ledger.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * M5.2: a reconciliation run through the API, saved, and safe to repeat. Other tests leave
 * unmatched deposits in the shared database, so every reference here is unique to this test and
 * assertions look only at this test's own lines and entries.
 */
@IntegrationTest
class ReconciliationApiTest {

    static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    record MatchRow(long lineId, String rule, String status, List<Long> entryIds) {}

    @Test
    void exactMatchesAreSavedAndARerunAddsNothing() throws Exception {
        String tag = tag();
        long asha = fixtures.newUserAccount();
        long deposit = fixtures.bankMove("DEPOSIT", asha, 150_000, "INV-" + tag + "-1");
        long withdrawal = fixtures.bankMove("WITHDRAWAL", asha, 2_500, "ATM-" + tag);
        String today = LocalDate.now(KOLKATA).toString();
        long statement = uploadStatement(
                tag,
                String.join(
                        "\n",
                        // Punctuation and case differ: normalization makes them equal.
                        tag + "-L1," + today + ",150000,inv " + tag + " 1,Salary",
                        tag + "-L2," + today + ",-2500,ATM/" + tag + ",Cash",
                        tag + "-L3," + today + ",777,NOBODY-" + tag + ","));

        reconcile(statement)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matched").value(2));

        assertThat(matchesOf(statement))
                .containsExactly(
                        new MatchRow(
                                lineId(tag + "-L1"), "EXACT", "CONFIRMED", List.of(fixtures.outsideEntryOf(deposit))),
                        new MatchRow(
                                lineId(tag + "-L2"),
                                "EXACT",
                                "CONFIRMED",
                                List.of(fixtures.outsideEntryOf(withdrawal))));

        // Re-run: nothing new is matched, nothing is duplicated.
        reconcile(statement)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matched").value(0));
        assertThat(matchesOf(statement)).hasSize(2);
        assertThat(jdbc.sql("SELECT count(*) FROM reconciliation_runs WHERE statement_id = :s")
                        .param("s", statement)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'RECONCILE' AND entity_id = :s")
                        .param("s", statement)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void unknownStatementIs404AndUsersCannotReconcile() throws Exception {
        reconcile(Long.MAX_VALUE).andExpect(status().isNotFound());
        mvc.perform(post("/reconciliations")
                        .with(fixtures.asOwnerOf(fixtures.newUserAccount()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statementId\": 1}"))
                .andExpect(status().isForbidden());
    }

    // ---------- helpers ----------

    private long uploadStatement(String tag, String rows) throws Exception {
        String csv = "bank_line_id,value_date,amount_paise,reference,description\n" + rows + "\n";
        String body = mvc.perform(multipart("/statements")
                        .file(new MockMultipartFile(
                                "file", tag + ".csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .with(fixtures.asStaff()))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private ResultActions reconcile(long statementId) throws Exception {
        return mvc.perform(post("/reconciliations")
                .with(fixtures.asStaff())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"statementId\": %d}".formatted(statementId)));
    }

    private long lineId(String bankLineId) {
        return jdbc.sql("SELECT id FROM statement_lines WHERE bank_line_id = :b")
                .param("b", bankLineId)
                .query(Long.class)
                .single();
    }

    private List<MatchRow> matchesOf(long statementId) {
        return jdbc.sql("""
                        SELECT m.statement_line_id, m.rule, m.status,
                               array_agg(me.entry_id ORDER BY me.entry_id) AS entry_ids
                        FROM matches m
                        JOIN statement_lines l ON l.id = m.statement_line_id
                        JOIN match_entries me ON me.match_id = m.id
                        WHERE l.statement_id = :s
                        GROUP BY m.id ORDER BY m.statement_line_id
                        """)
                .param("s", statementId)
                .query((rs, n) -> new MatchRow(
                        rs.getLong("statement_line_id"), rs.getString("rule"), rs.getString("status"), List.of((Long[])
                                rs.getArray("entry_ids").getArray())))
                .list();
    }

    private static String tag() {
        return "R"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
