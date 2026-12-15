package io.github.ansonrock777.ledger.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.Race;
import io.github.ansonrock777.ledger.support.Race.Outcome;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Two staff members clicking at the same moment: uploads, runs and decisions still happen once. */
@IntegrationTest
class ReconciliationRaceTest {

    private static final String HEADER = "bank_line_id,value_date,amount_paise,reference,description\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    ReconciliationService service;

    @Autowired
    JdbcClient jdbc;

    @Test
    void theSameFileUploadedEightTimesAtOnceIsStoredOnce() {
        String tag = tag();
        String csv = HEADER + tag + "-1," + today() + ",100,X,\n";
        RequestPostProcessor staff = fixtures.asStaff();

        assertThat(statuses(Race.run(8, i -> upload(csv, staff))))
                .containsExactlyInAnyOrder(201, 409, 409, 409, 409, 409, 409, 409);
        assertThat(linesOf(tag)).isEqualTo(1);
    }

    @Test
    void filesSharingLinesInOppositeOrderNeverGive500OrDuplicates() {
        // Each upload inserts the shared ids in the other's reverse order: a deadlock in waiting.
        for (int round = 0; round < 5; round++) {
            String tag = tag();
            List<String> rows = new ArrayList<>();
            for (int n = 0; n < 200; n++) {
                rows.add(tag + "-" + n + "," + today() + ",100,X,");
            }
            String forward = HEADER + String.join("\n", rows) + "\n";
            String backward = HEADER + String.join("\n", rows.reversed()) + "\n";
            RequestPostProcessor staff = fixtures.asStaff();

            List<Integer> statuses = statuses(Race.run(2, i -> upload(i == 0 ? forward : backward, staff)));

            assertThat(Collections.frequency(statuses, 201)).isEqualTo(1);
            assertThat(statuses).allMatch(s -> s == 201 || s == 409 || s == 503);
            assertThat(linesOf(tag)).isEqualTo(200);
        }
    }

    @Test
    void sixRunsOfOneStatementAtOnceMatchAndRaiseBreaksOnce() {
        String tag = tag();
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), 123_400, "RACE-" + tag);
        upload(
                HEADER + tag + "-1," + today() + ",123400,RACE-" + tag + ",\n" + tag + "-2," + today()
                        + ",60000001,LOST-" + tag + ",\n",
                fixtures.asStaff());
        long statement = jdbc.sql("SELECT statement_id FROM statement_lines WHERE bank_line_id = :b")
                .param("b", tag + "-1")
                .query(Long.class)
                .single();
        long staff = fixtures.staffUserId();

        var runs = Race.run(6, i -> service.reconcile(statement, staff));

        assertThat(runs).allSatisfy(o -> assertThat(o.error()).isNull());
        assertThat(runs.stream().mapToInt(o -> o.value().matched()).sum()).isEqualTo(1);
        assertThat(count("matches", tag + "-1")).isEqualTo(1);
        assertThat(count("breaks", tag + "-2")).isEqualTo(1);
    }

    @Test
    void confirmAndRejectAtOnceDecideOnceAndOneBreakIsExplainedOnce() {
        String tag = tag();
        long amount = 70_000_001 + 2 * (System.nanoTime() % 1_000_000);
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "INV-" + tag + "-1023");
        upload(
                HEADER + tag + "-1," + today() + "," + amount + ",INV-" + tag + "-1032,\n" + tag + "-2," + today()
                        + ",60000003,LOST-" + tag + ",\n",
                fixtures.asStaff());
        long statement = jdbc.sql("SELECT statement_id FROM statement_lines WHERE bank_line_id = :b")
                .param("b", tag + "-1")
                .query(Long.class)
                .single();
        service.reconcile(statement, fixtures.staffUserId());
        long match = idOf("matches", tag + "-1");
        long lost = idOf("breaks", tag + "-2");
        RequestPostProcessor staff = fixtures.asStaff();

        assertThat(statuses(Race.run(
                        6, i -> send("/matches/%d/%s".formatted(match, i % 2 == 0 ? "confirm" : "reject"), "", staff))))
                .containsExactlyInAnyOrder(200, 409, 409, 409, 409, 409);
        assertThat(statuses(Race.run(
                        4, i -> send("/breaks/%d/explain".formatted(lost), "{\"note\": \"n%d\"}".formatted(i), staff))))
                .containsExactlyInAnyOrder(200, 409, 409, 409);
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM audit_log
                        WHERE (entity = 'match' AND entity_id = :m) OR (entity = 'break' AND entity_id = :b)
                        """)
                        .param("m", match)
                        .param("b", lost)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    // ---------- helpers ----------

    private int upload(String csv, RequestPostProcessor who) {
        try {
            return mvc.perform(multipart("/statements")
                            .file(new MockMultipartFile(
                                    "file", "race.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                            .with(who))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int send(String path, String body, RequestPostProcessor who) {
        try {
            return mvc.perform(post(path)
                            .with(who)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Integer> statuses(List<Outcome<Integer>> outcomes) {
        assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).isNull());
        return outcomes.stream().map(Outcome::value).toList();
    }

    private long linesOf(String tag) {
        return jdbc.sql("SELECT count(*) FROM statement_lines WHERE bank_line_id LIKE :t")
                .param("t", tag + "-%")
                .query(Long.class)
                .single();
    }

    /** {@code table} is one of two constants above, never input. */
    private long count(String table, String bankLineId) {
        return jdbc.sql("SELECT count(*) FROM " + table
                        + " t JOIN statement_lines l ON l.id = t.statement_line_id WHERE l.bank_line_id = :b")
                .param("b", bankLineId)
                .query(Long.class)
                .single();
    }

    private long idOf(String table, String bankLineId) {
        return jdbc.sql("SELECT t.id FROM " + table
                        + " t JOIN statement_lines l ON l.id = t.statement_line_id WHERE l.bank_line_id = :b")
                .param("b", bankLineId)
                .query(Long.class)
                .single();
    }

    private static String today() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
    }

    private static String tag() {
        return "Q"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
