package io.github.ansonrock777.ledger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class HealthEndpointTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void envAndOtherActuatorEndpointsAreNotExposed() throws Exception {
        // application.yml imports .env (passwords) into the Spring environment; /actuator/env must stay hidden.
        for (String path : new String[] {"/actuator/env", "/actuator/beans", "/actuator/configprops"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            // Even STAFF gets 404: the endpoints are not exposed at all, not just locked.
            mvc.perform(get(path).with(fixtures.asStaff())).andExpect(status().isNotFound());
        }
    }
}
