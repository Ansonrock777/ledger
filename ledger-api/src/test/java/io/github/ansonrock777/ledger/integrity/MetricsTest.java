package io.github.ansonrock777.ledger.integrity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.transfer.Posting;
import io.github.ansonrock777.ledger.transfer.TransferService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** M4.5: transfers_posted counts commits only; idempotent_replays counts replays. */
@IntegrationTest
class MetricsTest {

    @Autowired
    TransferService transfers;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    MeterRegistry meters;

    @Autowired
    MockMvc mvc;

    @Test
    void countersMoveOnCommitsAndReplaysButNotOnFailures() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 1_000);
        double posted = count("transfers_posted", "TRANSFER");
        double replays = meters.counter("idempotent_replays").count();

        Posting ok = new Posting("TRANSFER", asha, ravi, 400, fixtures.ownerOf(asha), key(), null, null, null);
        transfers.post(ok);
        transfers.post(ok); // replay
        try {
            transfers.post(
                    new Posting("TRANSFER", asha, ravi, 999_999, fixtures.ownerOf(asha), key(), null, null, null));
        } catch (ApiProblem expected) {
            // 422: rolled back, so not counted
        }

        assertThat(count("transfers_posted", "TRANSFER")).isEqualTo(posted + 1);
        assertThat(meters.counter("idempotent_replays").count()).isEqualTo(replays + 1);
        mvc.perform(get("/actuator/metrics/transfers_posted").with(fixtures.asStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("transfers_posted"));
    }

    private double count(String name, String kind) {
        Counter c = meters.find(name).tag("kind", kind).counter();
        return c == null ? 0 : c.count();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
