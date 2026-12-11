package io.github.ansonrock777.ledger.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** M5.1: statement upload through the API. */
@IntegrationTest
class StatementApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Test
    void goodFileIsStoredAndCanBeReadBack() throws Exception {
        String id = uid();
        String csv = StatementCsv.HEADER + "\n" + id + "-1,2026-12-01,150000,INV-1023,Salary\n" + id
                + "-2,2026-12-02,-2500,\"ATM, MG Road\",\n";
        String location = upload(csv, "C:\\fakepath\\dec.csv", fixtures.asStaff())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filename").value("dec.csv"))
                .andExpect(jsonPath("$.lineCount").value(2))
                .andExpect(
                        jsonPath("$.sha256").value(StatementController.sha256Hex(csv.getBytes(StandardCharsets.UTF_8))))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        mvc.perform(get(location).with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].bankLineId").value(id + "-1"))
                .andExpect(jsonPath("$.lines[0].amountPaise").value(150_000))
                .andExpect(jsonPath("$.lines[1].reference").value("ATM, MG Road"))
                .andExpect(jsonPath("$.lines[1].description").isEmpty());
    }

    @Test
    void sameFileTwiceIsRefused() throws Exception {
        String csv = StatementCsv.HEADER + "\n" + uid() + ",2026-12-01,100,X,\n";
        upload(csv, "a.csv", fixtures.asStaff()).andExpect(status().isCreated());
        upload(csv, "renamed.csv", fixtures.asStaff())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This exact file was already uploaded."));
    }

    @Test
    void aBankLineIdFromAnEarlierStatementIsRefusedAndNothingIsSaved() throws Exception {
        String id = uid();
        upload(StatementCsv.HEADER + "\n" + id + ",2026-12-01,100,X,\n", "a.csv", fixtures.asStaff())
                .andExpect(status().isCreated());
        String fresh = uid();
        upload(
                        StatementCsv.HEADER + "\n" + fresh + ",2026-12-01,100,Y,\n" + id + ",2026-12-01,100,X,\n",
                        "b.csv",
                        fixtures.asStaff())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0]").value("bank_line_id " + id));
        assertThat(linesWithId(fresh)).isZero();
    }

    @Test
    void malformedRowsAre400WithLineNumbersAndNothingIsSaved() throws Exception {
        String good = uid();
        upload(
                        StatementCsv.HEADER + "\n" + good + ",2026-12-01,100,X,\nB2,2026-12-01,1.50,X,\n",
                        "bad.csv",
                        fixtures.asStaff())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid statement"))
                .andExpect(jsonPath("$.errors[0]")
                        .value("line 3: amount_paise must be a whole number of paise like 150000 or -2500"));
        assertThat(linesWithId(good)).isZero();
    }

    @Test
    void oversizedFileIsRefused() throws Exception {
        byte[] big = new byte[(int) StatementController.MAX_BYTES + 1];
        mvc.perform(multipart("/statements")
                        .file(new MockMultipartFile("file", "big.csv", "text/csv", big))
                        .with(fixtures.asStaff()))
                .andExpect(status().isContentTooLarge());
    }

    @Test
    void usersCannotUploadOrReadStatements() throws Exception {
        RequestPostProcessor user = fixtures.asOwnerOf(fixtures.newUserAccount());
        upload(StatementCsv.HEADER + "\n" + uid() + ",2026-12-01,100,X,\n", "a.csv", user)
                .andExpect(status().isForbidden());
        mvc.perform(get("/statements/1").with(user)).andExpect(status().isForbidden());
        mvc.perform(get("/statements/%d".formatted(Long.MAX_VALUE)).with(fixtures.asStaff()))
                .andExpect(status().isNotFound());
    }

    private ResultActions upload(String csv, String filename, RequestPostProcessor who) throws Exception {
        return mvc.perform(multipart("/statements")
                .file(new MockMultipartFile("file", filename, "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                .with(who));
    }

    private long linesWithId(String bankLineId) {
        return jdbc.sql("SELECT count(*) FROM statement_lines WHERE bank_line_id = :b")
                .param("b", bankLineId)
                .query(Long.class)
                .single();
    }

    private static String uid() {
        return "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }
}
