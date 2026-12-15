package io.github.ansonrock777.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Input the database would refuse must be a 400 from us, never a 500: NUL characters, amounts that
 * would overflow, huge bodies, impossible dates.
 */
@IntegrationTest
class HostileInputTest {

    private static final String NUL = "\\u0000"; // as a JSON escape

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Test
    void controlCharactersInTextAre400() throws Exception {
        long asha = fixtures.newUserAccount();
        deposit(asha, "100", "REF", "a" + NUL + "b")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.memo").exists());
        deposit(asha, "100", "REF" + NUL, "ok")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bankReference").exists());
        deposit(asha, "100", "REF\\n1", "ok").andExpect(status().isBadRequest());
        fixtures.deposit(asha, 1_000);
        mvc.perform(post("/transfers")
                        .with(fixtures.asOwnerOf(asha))
                        .header("Idempotency-Key", key())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 1, \"memo\": \"%s\"}"
                                .formatted(asha, fixtures.newUserAccount(), NUL)))
                .andExpect(status().isBadRequest());
        // A memo may span lines and use any language.
        deposit(asha, "100", "REF-1", "line 1\\nनमस्ते").andExpect(status().isCreated());
        assertThat(fixtures.balance(asha)).isEqualTo(1_100);
    }

    @Test
    void anExplanationOfOnlyExoticSpacesOrWithNulIs400() throws Exception {
        for (String note : new String[] {"\\u2003", "x" + NUL}) {
            mvc.perform(post("/breaks/%d/explain".formatted(Long.MAX_VALUE))
                            .with(fixtures.asStaff())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"note\": \"%s\"}".formatted(note)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void amountsAboveTheLimitAre400SoBalancesCannotOverflow() throws Exception {
        long asha = fixtures.newUserAccount();
        deposit(asha, "1000000000000000", "BIG", "x")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("amountPaise")));
        deposit(asha, Long.toString(Long.MAX_VALUE), "BIG", "x").andExpect(status().isBadRequest());
        deposit(asha, "9223372036854775808", "BIG", "x").andExpect(status().isBadRequest()); // does not fit a long
        assertThat(fixtures.balance(asha)).isZero();
    }

    @Test
    void hugeJsonBodiesAreRefused() throws Exception {
        long asha = fixtures.newUserAccount();
        // Valid JSON, padded with spaces: only its size is wrong.
        String body = "{\"accountId\": %d, \"amountPaise\": 100, %s \"bankReference\": \"R\"}"
                .formatted(asha, " ".repeat(200_000));
        mvc.perform(post("/deposits")
                        .with(fixtures.asStaff())
                        .header("Idempotency-Key", key())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("too large")));
        assertThat(fixtures.balance(asha)).isZero();
    }

    @Test
    void impossibleDatesInAStatementAre400WithTheLineNumber() throws Exception {
        for (String date : new String[] {"+999999999-12-31", "-5000-01-01", "0000-01-01", "2026-02-30"}) {
            String csv = "bank_line_id,value_date,amount_paise,reference,description\n" + "H" + key() + "," + date
                    + ",100,X,\n";
            mvc.perform(multipart("/statements")
                            .file(new MockMultipartFile(
                                    "file", "h.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                            .with(fixtures.asStaff()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0]").value("line 2: value_date must be a date like 2026-12-11"));
        }
    }

    @Test
    void oddPathsQueriesAndLoginsAreNever500() throws Exception {
        long asha = fixtures.newUserAccount();
        mvc.perform(get("/accounts/99999999999999999999").with(fixtures.asStaff()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/accounts/%d/balance".formatted(asha))
                        .param("at", "0000-01-01")
                        .with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise").value(0));
        mvc.perform(get("/me").with(httpBasic("nul\u0000user", "pw"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").header("Authorization", "Basic !!!not-base64")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/statements").with(fixtures.asStaff())).andExpect(status().isBadRequest()); // no file
    }

    private ResultActions deposit(long account, String amount, String reference, String memo) throws Exception {
        return mvc.perform(post("/deposits")
                .with(fixtures.asStaff())
                .header("Idempotency-Key", key())
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content("{\"accountId\": %d, \"amountPaise\": %s, \"bankReference\": \"%s\", \"memo\": \"%s\"}"
                        .formatted(account, amount, reference, memo)));
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
