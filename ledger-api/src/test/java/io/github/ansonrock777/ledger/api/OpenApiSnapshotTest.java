package io.github.ansonrock777.ledger.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The review UI's TypeScript types are generated from review-ui/openapi.json (M8.1). This test
 * keeps that file equal to what the API really serves, so the UI cannot drift from the API.
 * After an API change: run with "-Dopenapi.write=true" once, then commit the file.
 */
@IntegrationTest
class OpenApiSnapshotTest {

    static final Path SNAPSHOT = Path.of("..", "review-ui", "openapi.json");

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void reviewUiSnapshotMatchesTheLiveDocument() throws Exception {
        String live = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        // springdoc adds the request's host as "servers"; that is not part of the contract.
        JsonNode doc = json.readTree(live);
        ((tools.jackson.databind.node.ObjectNode) doc).remove("servers");
        String pretty =
                json.writerWithDefaultPrettyPrinter().writeValueAsString(doc).replace("\r\n", "\n") + "\n";
        if (Boolean.getBoolean("openapi.write")) {
            Files.writeString(SNAPSHOT, pretty);
        }
        assertThat(Files.exists(SNAPSHOT))
                .as("missing %s: run this test once with -Dopenapi.write=true", SNAPSHOT)
                .isTrue();
        assertThat(Files.readString(SNAPSHOT).replace("\r\n", "\n"))
                .as("API changed: re-run with -Dopenapi.write=true, then regenerate the UI types (npm run gen:api)")
                .isEqualTo(pretty);
        assertThat(doc.at("/components/securitySchemes/basic/scheme").asString())
                .isEqualTo("basic");
    }

    @Test
    void theReviewUiMayReadTheHeadersItNeeds() throws Exception {
        mvc.perform(get("/me").header("Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("X-Request-Id")))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("Retry-After")));
    }

    @Test
    void onlyTheReviewUiOriginMayCallTheApiFromABrowser() throws Exception {
        mvc.perform(options("/me")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        mvc.perform(options("/me")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
