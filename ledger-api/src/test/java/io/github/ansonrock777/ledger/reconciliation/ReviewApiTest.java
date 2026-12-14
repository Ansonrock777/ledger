package io.github.ansonrock777.ledger.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * M6-M7.2 through the API: suggestions confirmed or rejected, breaks listed, opened and explained.
 * Shared database: amounts here are large, odd and unique per test, so no other test's leftover
 * deposit can be matched to these lines by amount, date or group.
 */
@IntegrationTest
class ReviewApiTest {

    private static final AtomicLong UNIQUE = new AtomicLong(System.nanoTime() % 1_000_000);

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    MeterRegistry meters;

    @Test
    void aTypoBecomesASuggestionThatStaffConfirmOnce() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        long deposit = fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "INV-" + tag + "-1023");
        long statement = upload(tag, typoLine(tag + "-L1", amount, "INV-" + tag + "-1032"));

        reconcile(statement).andExpect(jsonPath("$.suggested").value(1));
        long matchId = matchOfLine(tag + "-L1");
        mvc.perform(get("/matches?status=SUGGESTED").with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].rule".formatted(matchId)).value("FUZZY_REF"));

        mvc.perform(post("/matches/%d/confirm".formatted(matchId)).with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.entries[0].id").value(fixtures.outsideEntryOf(deposit)))
                .andExpect(jsonPath("$.entries[0].amountPaise").value(amount));
        mvc.perform(post("/matches/%d/confirm".formatted(matchId)).with(fixtures.asStaff()))
                .andExpect(status().isConflict());
        mvc.perform(post("/matches/%d/reject".formatted(Long.MAX_VALUE)).with(fixtures.asStaff()))
                .andExpect(status().isNotFound());
        assertThat(auditRows("CONFIRM_MATCH", matchId)).isEqualTo(1);
    }

    @Test
    void aRejectedSuggestionIsNeverProposedAgainAndItsLineBecomesABreak() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "INV-" + tag + "-1023");
        long statement = upload(tag, typoLine(tag + "-L1", amount, "INV-" + tag + "-1032"));
        reconcile(statement);
        long matchId = matchOfLine(tag + "-L1");

        mvc.perform(post("/matches/%d/reject".formatted(matchId)).with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // Re-run: the same pair is not suggested again; both sides are now breaks.
        reconcile(statement).andExpect(jsonPath("$.suggested").value(0));
        assertThat(breakType(tag + "-L1")).isEqualTo("MISSING_IN_LEDGER");
    }

    @Test
    void breaksAreListedOpenedAndExplainedOnce() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        long statement = upload(tag, line(tag + "-L1", amount, "NOBODY-" + tag));
        reconcile(statement).andExpect(jsonPath("$.breaks").value(1));
        long breakId = breakOfLine(tag + "-L1");
        double openBefore = meters.get("breaks_open").gauge().value();

        mvc.perform(get("/breaks?status=OPEN&type=MISSING_IN_LEDGER").with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.OPEN").isNumber())
                .andExpect(jsonPath("$.items[?(@.id == %d)].line.bankLineId".formatted(breakId))
                        .value(tag + "-L1"));
        mvc.perform(get("/breaks/%d".formatted(breakId)).with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breakInfo.type").value("MISSING_IN_LEDGER"))
                .andExpect(jsonPath("$.breakInfo.line.amountPaise").value(amount))
                .andExpect(jsonPath("$.candidateEntries").isArray());

        explain(breakId, "   ").andExpect(status().isBadRequest());
        explain(breakId, "Bank fee reversal, agreed with the bank on the phone.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPLAINED"))
                .andExpect(jsonPath("$.note").value("Bank fee reversal, agreed with the bank on the phone."))
                .andExpect(jsonPath("$.explainedByName").isString());
        explain(breakId, "again").andExpect(status().isConflict());
        assertThat(meters.get("breaks_open").gauge().value()).isEqualTo(openBefore - 1);
        assertThat(auditRows("EXPLAIN_BREAK", breakId)).isEqualTo(1);

        mvc.perform(get("/breaks?status=NOPE").with(fixtures.asStaff())).andExpect(status().isBadRequest());
        mvc.perform(get("/breaks/%d".formatted(Long.MAX_VALUE)).with(fixtures.asStaff()))
                .andExpect(status().isNotFound());
    }

    @Test
    void anOpenBreakClosesItselfWhenALaterRunMatchesItsLine() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        long statement = upload(tag, line(tag + "-L1", amount, "LATE-" + tag));
        reconcile(statement);
        long breakId = breakOfLine(tag + "-L1");

        // The deposit is booked late; the next run matches the line and closes the break.
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "LATE-" + tag);
        reconcile(statement).andExpect(jsonPath("$.matched").value(1));
        mvc.perform(get("/breaks/%d".formatted(breakId)).with(fixtures.asStaff()))
                .andExpect(jsonPath("$.breakInfo.status").value("EXPLAINED"))
                .andExpect(jsonPath("$.breakInfo.note").value(org.hamcrest.Matchers.startsWith("Matched (EXACT)")));
    }

    @Test
    void aPendingSuggestionLeavesTheOldBreakOpenUntilAHumanConfirmsIt() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        long statement = upload(tag, typoLine(tag + "-L1", amount, "INV-" + tag + "-1032"));
        reconcile(statement);
        long breakId = breakOfLine(tag + "-L1"); // MISSING_IN_LEDGER: nothing booked yet

        // A deposit with a typo in its reference arrives: the next run only SUGGESTS it.
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "INV-" + tag + "-1023");
        reconcile(statement).andExpect(jsonPath("$.suggested").value(1));
        assertThat(breakStatus(breakId)).isEqualTo("OPEN");

        // Rejected: the line is still unexplained, and its break says so.
        long matchId = matchOfLine(tag + "-L1");
        mvc.perform(post("/matches/%d/reject".formatted(matchId)).with(fixtures.asStaff()))
                .andExpect(status().isOk());
        reconcile(statement);
        assertThat(breakStatus(breakId)).isEqualTo("OPEN");
    }

    @Test
    void confirmingASuggestionSettlesTheOldBreak() throws Exception {
        long amount = bigOddAmount();
        String tag = tag();
        long statement = upload(tag, typoLine(tag + "-L1", amount, "INV-" + tag + "-1032"));
        reconcile(statement);
        long breakId = breakOfLine(tag + "-L1");
        fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), amount, "INV-" + tag + "-1023");
        reconcile(statement);

        mvc.perform(post("/matches/%d/confirm".formatted(matchOfLine(tag + "-L1")))
                        .with(fixtures.asStaff()))
                .andExpect(status().isOk());
        assertThat(breakStatus(breakId)).isEqualTo("EXPLAINED");
    }

    @Test
    void anAmbiguousGroupShowsTheEntriesItCouldNotChooseBetween() throws Exception {
        // Large parts, so they sort ahead of other tests' leftovers in the candidate list.
        long part = 4 * bigOddAmount();
        String tag = tag();
        // Reconcile before anything is booked, so the engine never sees the parts (it weighs only 20
        // and this database is shared); its grouping is tested in MatchingStepsTest.
        reconcile(upload(tag, line(tag + "-L1", 2 * part + 1, "BULK-" + tag)));
        long missing = breakOfLine(tag + "-L1");
        long[] parts = {part + 1, part, part + 3, part - 2};
        long[] entries = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            long deposit = fixtures.bankMove("DEPOSIT", fixtures.newUserAccount(), parts[i], "P" + i + "-" + tag);
            entries[i] = fixtures.outsideEntryOf(deposit);
        }
        // Neither of these can be a part: one is larger than the line, one goes the other way.
        long account = fixtures.newUserAccount();
        long larger = fixtures.outsideEntryOf(fixtures.bankMove("DEPOSIT", account, 3 * part, "BIG-" + tag));
        long out = fixtures.outsideEntryOf(fixtures.bankMove("WITHDRAWAL", account, part, "OUT-" + tag));
        long ambiguous = jdbc.sql("""
                        INSERT INTO breaks (run_id, type, statement_line_id)
                        SELECT run_id, 'AMBIGUOUS_GROUP', statement_line_id FROM breaks WHERE id = :id
                        RETURNING id
                        """).param("id", missing).query(Long.class).single();

        var group = mvc.perform(get("/breaks/%d".formatted(ambiguous)).with(fixtures.asStaff()))
                .andExpect(status().isOk());
        var single = mvc.perform(get("/breaks/%d".formatted(missing)).with(fixtures.asStaff()))
                .andExpect(status().isOk());
        String candidate = "$.candidateEntries[?(@.id == %d)]";
        for (long entry : entries) {
            group.andExpect(jsonPath(candidate.formatted(entry)).isNotEmpty());
            single.andExpect(jsonPath(candidate.formatted(entry)).isEmpty());
        }
        group.andExpect(jsonPath(candidate.formatted(larger)).isEmpty())
                .andExpect(jsonPath(candidate.formatted(out)).isEmpty());
    }

    @Test
    void usersCannotSeeOrDecideAnything() throws Exception {
        var user = fixtures.asOwnerOf(fixtures.newUserAccount());
        mvc.perform(get("/breaks").with(user)).andExpect(status().isForbidden());
        mvc.perform(get("/matches").with(user)).andExpect(status().isForbidden());
        mvc.perform(post("/matches/1/confirm").with(user)).andExpect(status().isForbidden());
        mvc.perform(post("/breaks/1/explain")
                        .with(user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"x\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- helpers ----------

    /** Above 10,000,000 paise and odd: no 2-5 of the other tests' deposits add up to it. */
    private static long bigOddAmount() {
        return 50_000_001 + 2 * UNIQUE.incrementAndGet();
    }

    /**
     * Value date 5 days before today, the booking date: outside the 3-day AMOUNT_DATE window, so
     * only FUZZY_REF can pair them (within the window AMOUNT_DATE would confirm it on its own).
     */
    private static String typoLine(String id, long amount, String reference) {
        return "%s,%s,%d,%s,"
                .formatted(id, LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(5), amount, reference);
    }

    private static String line(String id, long amount, String reference) {
        return "%s,%s,%d,%s,".formatted(id, LocalDate.now(ZoneId.of("Asia/Kolkata")), amount, reference);
    }

    private long upload(String tag, String rows) throws Exception {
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
                        .content("{\"statementId\": %d}".formatted(statementId)))
                .andExpect(status().isCreated());
    }

    private ResultActions explain(long breakId, String note) throws Exception {
        return mvc.perform(post("/breaks/%d/explain".formatted(breakId))
                .with(fixtures.asStaff())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("note", note))));
    }

    private long matchOfLine(String bankLineId) {
        return jdbc.sql("""
                        SELECT m.id FROM matches m JOIN statement_lines l ON l.id = m.statement_line_id
                        WHERE l.bank_line_id = :b AND m.status <> 'REJECTED'
                        """).param("b", bankLineId).query(Long.class).single();
    }

    private long breakOfLine(String bankLineId) {
        return jdbc.sql("""
                        SELECT b.id FROM breaks b JOIN statement_lines l ON l.id = b.statement_line_id
                        WHERE l.bank_line_id = :b
                        """).param("b", bankLineId).query(Long.class).single();
    }

    private String breakStatus(long breakId) {
        return jdbc.sql("SELECT status FROM breaks WHERE id = :id")
                .param("id", breakId)
                .query(String.class)
                .single();
    }

    private String breakType(String bankLineId) {
        return jdbc.sql("""
                        SELECT b.type FROM breaks b JOIN statement_lines l ON l.id = b.statement_line_id
                        WHERE l.bank_line_id = :b
                        """).param("b", bankLineId).query(String.class).single();
    }

    private long auditRows(String action, long entityId) {
        return jdbc.sql("SELECT count(*) FROM audit_log WHERE action = :a AND entity_id = :id")
                .param("a", action)
                .param("id", entityId)
                .query(Long.class)
                .single();
    }

    private static String tag() {
        return "V"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
