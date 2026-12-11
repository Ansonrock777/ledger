package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** M2.1 transfer path and M2.2 idempotency, through the HTTP API. */
@IntegrationTest
class TransferApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    // ---------- M2.1: accounts ----------

    @Test
    void createAndReadAnAccount() throws Exception {
        long owner = fixtures.newUser("USER");
        MvcResult created = mvc.perform(post("/accounts")
                        .with(fixtures.as(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerUserId\": %d}".formatted(owner)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/accounts/")))
                .andExpect(jsonPath("$.ownerUserId").value(owner))
                .andExpect(jsonPath("$.type").value("USER"))
                .andExpect(jsonPath("$.balancePaise").value(0))
                .andReturn();
        String location = created.getResponse().getHeader("Location");
        mvc.perform(get(location).with(fixtures.as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerUserId").value(owner));
    }

    @Test
    void accountErrors() throws Exception {
        mvc.perform(get("/accounts/999999999").with(fixtures.asStaff())).andExpect(status().isNotFound());
        mvc.perform(newAccount(fixtures.asStaff(), "{\"ownerUserId\": 999999999}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(newAccount(fixtures.asStaff(), "{\"ownerUserId\": %d}".formatted(fixtures.staffUserId())))
                .andExpect(status().isUnprocessableContent()); // accounts belong to USERs only
        mvc.perform(newAccount(fixtures.asStaff(), "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("STAFF must give ownerUserId."));
        mvc.perform(newAccount(fixtures.asStaff(), "{\"ownerUserId\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.ownerUserId").exists());
    }

    // ---------- M2.1: transfers ----------

    @Test
    void ashaSendsRaviFiveHundredRupees() throws Exception {
        long asha = funded(100_000);
        long ravi = fixtures.newUserAccount();

        transfer(key(), asha, ravi, 50_000, "dinner")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/transfers/")))
                .andExpect(jsonPath("$.kind").value("TRANSFER"))
                .andExpect(jsonPath("$.fromAccountId").value(asha))
                .andExpect(jsonPath("$.toAccountId").value(ravi))
                .andExpect(jsonPath("$.amountPaise").value(50_000))
                .andExpect(jsonPath("$.memo").value("dinner"))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].accountId").value(asha))
                .andExpect(jsonPath("$.entries[0].amountPaise").value(-50_000))
                .andExpect(jsonPath("$.entries[0].balanceAfterPaise").value(50_000))
                .andExpect(jsonPath("$.entries[1].accountId").value(ravi))
                .andExpect(jsonPath("$.entries[1].amountPaise").value(50_000))
                .andExpect(jsonPath("$.entries[1].balanceAfterPaise").value(50_000))
                .andExpect(header().doesNotExist(TransferController.REPLAYED));

        mvc.perform(get("/accounts/" + asha).with(fixtures.asOwnerOf(asha)))
                .andExpect(jsonPath("$.balancePaise").value(50_000));
        mvc.perform(get("/accounts/" + ravi).with(fixtures.asOwnerOf(ravi)))
                .andExpect(jsonPath("$.balancePaise").value(50_000));
    }

    @Test
    void insufficientFundsIs422AndSavesNothingNotEvenTheKey() throws Exception {
        long asha = funded(1_000);
        long ravi = fixtures.newUserAccount();
        String key = key();

        transfer(key, asha, ravi, 1_001, null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Insufficient funds"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(containsString("1000"))));
        assertThat(transfersWithKey(key)).isZero();
        assertThat(fixtures.balance(asha)).isEqualTo(1_000);

        // A failed request stores no key, so the same key works once the money is there (BUILD-PROMPT 5.5).
        fixtures.deposit(asha, 1);
        transfer(key, asha, ravi, 1_001, null).andExpect(status().isCreated());
    }

    @Test
    void validationErrorsAre400() throws Exception {
        long asha = funded(10_000);
        long ravi = fixtures.newUserAccount();

        mvc.perform(post("/transfers")
                        .with(fixtures.asOwnerOf(asha))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(asha, ravi, "100", null)))
                .andExpect(status().isBadRequest()); // no Idempotency-Key header
        transfer(key(), asha, ravi, 0, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amountPaise").exists());
        transfer(key(), asha, ravi, -5, null).andExpect(status().isBadRequest());
        transfer(key(), asha, asha, 100, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("different accounts")));
        transfer(key(), asha, ravi, 100, "x".repeat(141))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.memo").exists());
        raw(key(), "{\"fromAccountId\": %d, \"amountPaise\": 100}".formatted(asha))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.toAccountId").exists());
        raw("", body(asha, ravi, "100", null)).andExpect(status().isBadRequest());
        raw("k".repeat(256), body(asha, ravi, "100", null)).andExpect(status().isBadRequest());
        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
    }

    @Test
    void decimalOrTextAmountsAreRejectedNotRounded() throws Exception {
        long asha = funded(10_000);
        long ravi = fixtures.newUserAccount();
        raw(key(), body(asha, ravi, "1.5", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("amountPaise")));
        raw(key(), body(asha, ravi, "\"500\"", null)).andExpect(status().isBadRequest());
        raw(
                        key(),
                        "{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 1, \"amountPaise\": 999}"
                                .formatted(asha, ravi))
                .andExpect(status().isBadRequest());
        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
    }

    @Test
    void unknownFieldsAreRejectedNeverApplied() throws Exception {
        long asha = funded(10_000);
        long ravi = fixtures.newUserAccount();
        String withBalance = "{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 100, \"balance\": 999999}"
                .formatted(asha, ravi);
        raw(key(), withBalance)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unknown field 'balance' is not allowed."));
        long meera = fixtures.newUser("USER");
        mvc.perform(newAccount(fixtures.as(meera), "{\"ownerUserId\": %d, \"role\": \"STAFF\"}".formatted(meera)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unknown field 'role' is not allowed."));
    }

    @Test
    void unknownAccountsAre404AndWrongAccountTypesAre422() throws Exception {
        long asha = funded(10_000);
        transfer(key(), asha, 999_999_999L, 100, null).andExpect(status().isNotFound());
        transfer(key(), 999_999_998L, asha, 100, null).andExpect(status().isNotFound());
        // OUTSIDE is only for deposits and withdrawals (M4.2), never a user-to-user transfer.
        transfer(key(), asha, fixtures.outsideAccountId(), 100, null).andExpect(status().isUnprocessableContent());
        transfer(key(), fixtures.outsideAccountId(), asha, 100, null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Wrong account type"));
        // The key is checked before any lookup: a bad key is 400 even for an unknown account.
        raw("", body(999_999_997L, asha, "100", null)).andExpect(status().isBadRequest());
    }

    @Test
    void errorRepliesContainNoInternalDetail() throws Exception {
        long asha = funded(1_000);
        long ravi = fixtures.newUserAccount();
        List<MvcResult> errors = new ArrayList<>();
        errors.add(transfer(key(), asha, ravi, 5_000, null).andReturn()); // 422
        errors.add(raw(key(), "{not json").andReturn()); // 400 parse error
        errors.add(raw(key(), body(asha, ravi, "1.5", null)).andReturn()); // 400 type error
        errors.add(transfer(key(), asha, 999_999_999L, 100, null).andReturn()); // 404
        errors.add(mvc.perform(get("/accounts/not-a-number").with(fixtures.asStaff()))
                .andReturn()); // 400 path type
        for (MvcResult r : errors) {
            String body = r.getResponse().getContentAsString();
            assertThat(r.getResponse().getContentType()).contains("application/problem+json");
            assertThat(body)
                    .as(body)
                    .doesNotContain("Exception", "\tat ", "org.springframework", "tools.jackson", "SQL", "ERROR:")
                    .doesNotContainIgnoringCase("stack");
        }
    }

    @Test
    void sqlLookingMemoIsStoredAsPlainText() throws Exception {
        long asha = funded(1_000);
        long ravi = fixtures.newUserAccount();
        String memo = "'; DROP TABLE entries; --";
        transfer(key(), asha, ravi, 100, memo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memo").value(memo));
        assertThat(jdbc.sql("SELECT count(*) FROM transfers WHERE memo = :m")
                        .param("m", memo)
                        .query(Long.class)
                        .single())
                .isGreaterThanOrEqualTo(1);
        assertThat(jdbc.sql("SELECT to_regclass('public.entries') IS NOT NULL")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    // ---------- M2.2: idempotency ----------

    @Test
    void T1_sameRequestTenTimesMovesMoneyOnce() throws Exception {
        long asha = funded(100_000);
        long ravi = fixtures.newUserAccount();
        String key = key();

        String first = transfer(key, asha, ravi, 30_000, "rent")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        for (int i = 0; i < 9; i++) {
            String again = transfer(key, asha, ravi, 30_000, "rent")
                    .andExpect(status().isOk())
                    .andExpect(header().string(TransferController.REPLAYED, "true"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(again).isEqualTo(first);
        }
        assertThat(transfersWithKey(key)).isEqualTo(1);
        assertThat(fixtures.balance(asha)).isEqualTo(70_000);
        assertThat(fixtures.balance(ravi)).isEqualTo(30_000);
    }

    @Test
    void sameKeyWithADifferentRequestIs409() throws Exception {
        long asha = funded(100_000);
        long ravi = fixtures.newUserAccount();
        String key = key();
        transfer(key, asha, ravi, 10_000, null).andExpect(status().isCreated());
        transfer(key, asha, ravi, 10_001, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("different request")));
        transfer(key, asha, fixtures.newUserAccount(), 10_000, null).andExpect(status().isConflict());
        assertThat(fixtures.balance(asha)).isEqualTo(90_000);
    }

    @Test
    void sameKeyIsScopedPerUser() throws Exception {
        long asha = funded(10_000);
        long meera = funded(10_000);
        long ravi = fixtures.newUserAccount();
        String key = key();
        transfer(key, asha, ravi, 1_000, null).andExpect(status().isCreated());
        transfer(key, meera, ravi, 1_000, null).andExpect(status().isCreated()); // another user, own key space
        assertThat(fixtures.balance(ravi)).isEqualTo(2_000);
    }

    @Test
    void jsonWhitespaceAndFieldOrderDoNotChangeTheRequestHash() throws Exception {
        long asha = funded(10_000);
        long ravi = fixtures.newUserAccount();
        String key = key();
        raw(key, "{\"fromAccountId\":%d,\"toAccountId\":%d,\"amountPaise\":700}".formatted(asha, ravi))
                .andExpect(status().isCreated());
        raw(key, "{ \"amountPaise\" : 700 ,\n \"toAccountId\": %d, \"fromAccountId\": %d }".formatted(ravi, asha))
                .andExpect(status().isOk())
                .andExpect(header().string(TransferController.REPLAYED, "true"));
    }

    // ---------- helpers ----------

    private long funded(long paise) {
        long account = fixtures.newUserAccount();
        fixtures.deposit(account, paise);
        return account;
    }

    private ResultActions transfer(String key, long from, long to, long amount, String memo) throws Exception {
        return raw(key, body(from, to, Long.toString(amount), memo));
    }

    private ResultActions raw(String key, String json) throws Exception {
        return mvc.perform(post("/transfers")
                .with(sender(json))
                .header(TransferController.IDEMPOTENCY_KEY, key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    /**
     * Logged in as the owner of the body's fromAccountId, so these tests exercise the transfer
     * rules, not the ownership rule (SecurityTest). No owner (unknown account, OUTSIDE, bad JSON): STAFF.
     */
    private RequestPostProcessor sender(String json) {
        Matcher m = Pattern.compile("\"fromAccountId\"\\s*:\\s*(\\d+)").matcher(json);
        Long owner = !m.find()
                ? null
                : jdbc.sql("SELECT owner_user_id FROM accounts WHERE id = :id")
                        .param("id", Long.parseLong(m.group(1)))
                        .query((rs, n) -> (Long) rs.getObject(1))
                        .optional()
                        .orElse(null);
        return owner == null ? fixtures.asStaff() : fixtures.as(owner);
    }

    private static MockHttpServletRequestBuilder newAccount(RequestPostProcessor who, String json) {
        return post("/accounts")
                .with(who)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private static String body(long from, long to, String amountJson, String memo) {
        String memoJson = memo == null ? "" : ", \"memo\": \"" + memo.replace("\"", "\\\"") + "\"";
        return "{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": %s%s}"
                .formatted(from, to, amountJson, memoJson);
    }

    private long transfersWithKey(String key) {
        return jdbc.sql("SELECT count(*) FROM transfers WHERE idempotency_key = :k")
                .param("k", key)
                .query(Long.class)
                .single();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
