package io.github.ansonrock777.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** BUILD-PROMPT 7.1, 11.6: structured JSON logs, with a request id on every line of a request. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class RequestIdTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JsonMapper json;

    @Test
    void aFailedTransferCanBeFollowedInTheJsonLogsByItsRequestId(CapturedOutput output) throws Exception {
        long poor = fixtures.newUserAccount();
        String id = "trace-" + UUID.randomUUID();
        mvc.perform(post("/transfers")
                        .with(fixtures.asOwnerOf(poor))
                        .header(RequestIdFilter.HEADER, id)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 100}"
                                .formatted(poor, fixtures.newUserAccount())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(header().string(RequestIdFilter.HEADER, id));

        String line =
                output.getAll().lines().filter(l -> l.contains(id)).findFirst().orElseThrow();
        JsonNode log = json.readTree(line); // the whole line is one JSON object
        assertThat(log.get("requestId").asString()).isEqualTo(id);
        assertThat(log.get("message").asString()).startsWith("POST /transfers -> 422 (");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY))
                .as("cleared for the next request")
                .isNull();
    }

    @Test
    void everyReplyHasAnIdAndUnsafeIdsAreReplaced() throws Exception {
        String uuid = "[0-9a-f-]{36}";
        mvc.perform(get("/me")) // also when the login is refused
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern(uuid)));
        for (String unsafe : new String[] {"", "a b", "x\",\"level\":\"ERROR", "i".repeat(65)}) {
            mvc.perform(get("/me").with(fixtures.asStaff()).header(RequestIdFilter.HEADER, unsafe))
                    .andExpect(status().isOk())
                    .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern(uuid)));
        }
    }
}
