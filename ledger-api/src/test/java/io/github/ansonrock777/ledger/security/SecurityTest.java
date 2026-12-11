package io.github.ansonrock777.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** M4.1: authentication (who are you?) and authorisation (may you do this?), BUILD-PROMPT 6.4. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class SecurityTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LoggingSystem loggingSystem;

    // ---------- authentication ----------

    @Test
    void noCredentialsIs401() throws Exception {
        mvc.perform(get("/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/accounts/" + fixtures.newUserAccount())).andExpect(status().isUnauthorized());
        mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(transfer(fixtures.newUserAccount(), fixtures.newUserAccount(), null))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void securityErrorsAreProblemDetailsWithoutABrowserLoginPrompt() throws Exception {
        // No WWW-Authenticate: a browser must never cache Basic credentials (CSRF, D-033).
        mvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.trace").doesNotExist());
        mvc.perform(get("/me").with(httpBasic("nobody-" + UUID.randomUUID(), "pw")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(content().contentType("application/problem+json"));
        mvc.perform(get("/admin/integrity").with(fixtures.asOwnerOf(fixtures.newUserAccount())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void wrongPasswordOrUnknownUserIs401() throws Exception {
        String name = "user-" + UUID.randomUUID();
        fixtures.newUser("USER", name, "right-password");
        mvc.perform(get("/me").with(httpBasic(name, "wrong-password"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").with(httpBasic("nobody-" + UUID.randomUUID(), "right-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void basicLoginChecksTheBcryptHashAndMeShowsWhoYouAre() throws Exception {
        String name = "user-" + UUID.randomUUID();
        long id = fixtures.newUser("USER", name, "right-password");
        mvc.perform(get("/me").with(httpBasic(name, "right-password")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.username").value(name))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        String hash = jdbc.sql("SELECT password_hash FROM users WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
        assertThat(hash).startsWith("$2a$").doesNotContain("right-password");
    }

    @Test
    void noSessionIsCreated() throws Exception {
        String name = "user-" + UUID.randomUUID();
        fixtures.newUser("USER", name, "pw");
        // A 401 would normally save the request in a session (to resume after login); stateless must not.
        mvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(r -> assertThat(r.getRequest().getSession(false)).isNull());
        mvc.perform(get("/me").with(httpBasic(name, "pw")))
                .andExpect(status().isOk())
                .andExpect(r -> assertThat(r.getRequest().getSession(false)).isNull());
    }

    @Test
    void logsNeverPrintPasswordsOrTheAuthorizationHeader(CapturedOutput output) throws Exception {
        String name = "user-" + UUID.randomUUID();
        String password = "secret-" + UUID.randomUUID();
        fixtures.newUser("USER", name, password);
        // The realistic leak is someone turning logging up while debugging, so test at that level.
        String[] loggers = {"org.springframework.security", "org.springframework.web", "io.github.ansonrock777"};
        try {
            for (String logger : loggers) {
                loggingSystem.setLogLevel(logger, LogLevel.TRACE);
            }
            mvc.perform(get("/me").with(httpBasic(name, password))).andExpect(status().isOk());
            mvc.perform(get("/me").with(httpBasic(name, password + "-wrong"))).andExpect(status().isUnauthorized());
        } finally {
            for (String logger : loggers) {
                loggingSystem.setLogLevel(logger, null);
            }
        }
        assertThat(output.getAll())
                .contains("SecurityContextHolder") // debug logging was really on (BasicAuthenticationFilter logs each
                // login)
                .doesNotContain(password, token(name, password), "Authorization: Basic");
    }

    // ---------- authorisation: roles ----------

    @Test
    void userOnAStaffEndpointIs403() throws Exception {
        mvc.perform(get("/admin/integrity").with(fixtures.asOwnerOf(fixtures.newUserAccount())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/integrity").with(fixtures.asStaff())).andExpect(status().isOk());
        // Metrics (M4.5) are STAFF-only too.
        mvc.perform(get("/actuator/metrics").with(fixtures.asOwnerOf(fixtures.newUserAccount())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
    }

    // ---------- authorisation: ownership (BOLA / IDOR) ----------

    @Test
    void userReadingSomeoneElsesAccountIs403() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        mvc.perform(get("/accounts/" + ravi).with(fixtures.asOwnerOf(asha)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.balancePaise").doesNotExist());
        mvc.perform(get("/accounts/" + asha).with(fixtures.asOwnerOf(asha))).andExpect(status().isOk());
        mvc.perform(get("/accounts/" + ravi).with(fixtures.asStaff())).andExpect(status().isOk());
    }

    @Test
    void ownershipHoldsThroughARealBasicLogin() throws Exception {
        // Other tests log in via fixtures.as(...); this one runs the whole Basic + BCrypt + lookup path.
        String name = "user-" + UUID.randomUUID();
        long me = fixtures.newUser("USER", name, "pw");
        long own = jdbc.sql("INSERT INTO accounts (owner_user_id, type) VALUES (:o, 'USER') RETURNING id")
                .param("o", me)
                .query(Long.class)
                .single();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(ravi, 10_000);
        fixtures.deposit(own, 1_000);
        mvc.perform(transfer(own, ravi, null).with(httpBasic(name, "pw"))).andExpect(status().isCreated());
        mvc.perform(transfer(ravi, own, null).with(httpBasic(name, "pw"))).andExpect(status().isForbidden());
        mvc.perform(get("/accounts/" + ravi).with(httpBasic(name, "pw"))).andExpect(status().isForbidden());
        assertThat(fixtures.balance(ravi)).isEqualTo(10_100); // only the allowed 100 paise arrived
    }

    @Test
    void userMovingSomeoneElsesMoneyIs403AndNothingMoves() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(ravi, 10_000);
        String key = UUID.randomUUID().toString();
        mvc.perform(transfer(ravi, asha, key).with(fixtures.asOwnerOf(asha))).andExpect(status().isForbidden());
        // STAFF moves money only through deposits, withdrawals and reversals, never someone's transfer.
        mvc.perform(transfer(ravi, asha, key).with(fixtures.asStaff())).andExpect(status().isForbidden());
        assertThat(fixtures.balance(ravi)).isEqualTo(10_000);
        assertThat(fixtures.balance(asha)).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM transfers WHERE idempotency_key = :k")
                        .param("k", key)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void transferIsRecordedAsInitiatedByTheLoggedInUser() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        fixtures.deposit(asha, 1_000);
        String key = UUID.randomUUID().toString();
        mvc.perform(transfer(asha, ravi, key).with(fixtures.asOwnerOf(asha))).andExpect(status().isCreated());
        assertThat(jdbc.sql("SELECT initiated_by FROM transfers WHERE idempotency_key = :k")
                        .param("k", key)
                        .query(Long.class)
                        .single())
                .isEqualTo(fixtures.ownerOf(asha));
    }

    @Test
    void userOpensAccountsOnlyForThemself() throws Exception {
        long me = fixtures.newUser("USER");
        long other = fixtures.newUser("USER");
        mvc.perform(newAccount(fixtures.as(me), "{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUserId").value(me));
        mvc.perform(newAccount(fixtures.as(me), "{\"ownerUserId\": %d}".formatted(other)))
                .andExpect(status().isForbidden());
        mvc.perform(newAccount(fixtures.asStaff(), "{\"ownerUserId\": %d}".formatted(other)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUserId").value(other));
    }

    // ---------- helpers ----------

    private static MockHttpServletRequestBuilder transfer(long from, long to, String key) {
        return post("/transfers")
                .header("Idempotency-Key", key == null ? UUID.randomUUID().toString() : key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 100}".formatted(from, to));
    }

    private static MockHttpServletRequestBuilder newAccount(RequestPostProcessor who, String json) {
        return post("/accounts")
                .with(who)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private static String token(String name, String password) {
        return Base64.getEncoder().encodeToString((name + ":" + password).getBytes());
    }
}
