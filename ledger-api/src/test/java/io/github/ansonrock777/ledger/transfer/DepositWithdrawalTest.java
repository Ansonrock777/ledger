package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.audit.AuditLog;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.IllegalTransactionStateException;

/** M4.2: deposits and withdrawals through OUTSIDE (STAFF only) and the audit trail. */
@IntegrationTest
class DepositWithdrawalTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AuditLog auditLog;

    record AuditRow(long actor, String action, String entity, long entityId, String detailRef, long detailAmount) {}

    @Test
    void staffDepositMovesMoneyInFromOutsideAndWritesAnAuditRow() throws Exception {
        long asha = fixtures.newUserAccount();
        long outside = fixtures.outsideAccountId();
        long outsideBefore = fixtures.balance(outside);
        String ref = ref();

        String location = move("/deposits", key(), fixtures.asStaff(), asha, 100_000, ref)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("DEPOSIT"))
                .andExpect(jsonPath("$.fromAccountId").value(outside))
                .andExpect(jsonPath("$.toAccountId").value(asha))
                .andExpect(jsonPath("$.amountPaise").value(100_000))
                .andExpect(jsonPath("$.bankReference").value(ref))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        assertThat(fixtures.balance(asha)).isEqualTo(100_000);
        assertThat(fixtures.balance(outside)).isEqualTo(outsideBefore - 100_000);
        long transferId = Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
        assertThat(auditRows(ref))
                .containsExactly(new AuditRow(fixtures.staffUserId(), "DEPOSIT", "transfer", transferId, ref, 100_000));
        assertThat(fixtures.accountProblems(asha)).isEmpty();
    }

    @Test
    void staffWithdrawalMovesMoneyOutToOutsideAndWritesAnAuditRow() throws Exception {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 100_000);
        String ref = ref();

        move("/withdrawals", key(), fixtures.asStaff(), asha, 30_000, ref)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.fromAccountId").value(asha))
                .andExpect(jsonPath("$.toAccountId").value(fixtures.outsideAccountId()))
                .andExpect(jsonPath("$.entries[0].accountId").value(asha))
                .andExpect(jsonPath("$.entries[0].amountPaise").value(-30_000))
                .andExpect(jsonPath("$.entries[0].balanceAfterPaise").value(70_000));

        assertThat(fixtures.balance(asha)).isEqualTo(70_000);
        assertThat(auditRows(ref)).singleElement().satisfies(row -> {
            assertThat(row.action()).isEqualTo("WITHDRAWAL");
            assertThat(row.actor()).isEqualTo(fixtures.staffUserId());
            assertThat(row.detailAmount()).isEqualTo(30_000);
        });
    }

    @Test
    void failedWithdrawalRollsBackItsAuditRowWithEverythingElse() throws Exception {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 1_000);
        String key = key();
        String ref = ref();

        // The audit row is inserted BEFORE the funds check, so this proves the rollback removes it.
        move("/withdrawals", key, fixtures.asStaff(), asha, 1_001, ref)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Insufficient funds"));

        assertThat(auditRows(ref)).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM transfers WHERE bank_reference = :r")
                        .param("r", ref)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(fixtures.balance(asha)).isEqualTo(1_000);
    }

    @Test
    void replayedDepositMovesMoneyOnceAndWritesOneAuditRow() throws Exception {
        long asha = fixtures.newUserAccount();
        String key = key();
        String ref = ref();

        move("/deposits", key, fixtures.asStaff(), asha, 5_000, ref).andExpect(status().isCreated());
        move("/deposits", key, fixtures.asStaff(), asha, 5_000, ref)
                .andExpect(status().isOk())
                .andExpect(header().string(TransferController.REPLAYED, "true"));
        move("/deposits", key, fixtures.asStaff(), asha, 5_001, ref).andExpect(status().isConflict());

        assertThat(fixtures.balance(asha)).isEqualTo(5_000);
        assertThat(auditRows(ref)).hasSize(1);
    }

    @Test
    void theKeyIsRequiredEverywhereAndCannotBeReusedOnAnotherEndpoint() throws Exception {
        long asha = fixtures.newUserAccount();
        long transferId = fixtures.deposit(asha, 1_000);
        String body = "{\"accountId\": %d, \"amountPaise\": 100, \"bankReference\": \"R\"}".formatted(asha);
        for (String path : new String[] {"/deposits", "/withdrawals", "/transfers/%d/reverse".formatted(transferId)}) {
            mvc.perform(post(path)
                            .with(fixtures.asStaff())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        String key = "cross-" + java.util.UUID.randomUUID();
        sameKey("/deposits", key, body).andExpect(status().isCreated());
        sameKey("/withdrawals", key, body).andExpect(status().isConflict());
        sameKey("/deposits", key, body.replace("}", ", \"balance\": 5}")).andExpect(status().isBadRequest());
        assertThat(fixtures.balance(asha)).isEqualTo(1_100);
    }

    private org.springframework.test.web.servlet.ResultActions sameKey(String path, String key, String body)
            throws Exception {
        return mvc.perform(post(path)
                .with(fixtures.asStaff())
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void usersCannotDepositOrWithdrawEvenIntoTheirOwnAccount() throws Exception {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 10_000);
        String ref = ref();

        move("/deposits", key(), fixtures.asOwnerOf(asha), asha, 1_000_000, ref)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
        move("/withdrawals", key(), fixtures.asOwnerOf(asha), asha, 10_000, ref).andExpect(status().isForbidden());

        assertThat(fixtures.balance(asha)).isEqualTo(10_000);
        assertThat(auditRows(ref)).isEmpty();
    }

    @Test
    void bankReferenceIsRequired() throws Exception {
        long asha = fixtures.newUserAccount();
        for (String body : new String[] {
            "{\"accountId\": %d, \"amountPaise\": 100}".formatted(asha),
            "{\"accountId\": %d, \"amountPaise\": 100, \"bankReference\": \"  \"}".formatted(asha),
            "{\"accountId\": %d, \"amountPaise\": 100, \"bankReference\": \"%s\"}".formatted(asha, "R".repeat(141))
        }) {
            mvc.perform(post("/deposits")
                            .with(fixtures.asStaff())
                            .header(TransferController.IDEMPOTENCY_KEY, key())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.bankReference").exists());
        }
        assertThat(fixtures.balance(asha)).isZero();
    }

    @Test
    void depositsGoOnlyToCustomerAccounts() throws Exception {
        move("/deposits", key(), fixtures.asStaff(), fixtures.outsideAccountId(), 100, ref())
                .andExpect(status().isBadRequest());
        move("/deposits", key(), fixtures.asStaff(), Long.MAX_VALUE, 100, ref()).andExpect(status().isNotFound());
    }

    @Test
    void customerTransfersWriteNoAuditRow() throws Exception {
        long asha = fixtures.newUserAccount();
        fixtures.deposit(asha, 1_000);
        String location = mvc.perform(post("/transfers")
                        .with(fixtures.asOwnerOf(asha))
                        .header(TransferController.IDEMPOTENCY_KEY, key())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": %d, \"toAccountId\": %d, \"amountPaise\": 500}"
                                .formatted(asha, fixtures.newUserAccount())))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");
        long transferId = Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity = 'transfer' AND entity_id = :id")
                        .param("id", transferId)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void auditRowsCanOnlyBeWrittenInsideATransaction() {
        // MANDATORY propagation: an audit row on its own could commit without the action it describes.
        assertThatThrownBy(() -> auditLog.record(fixtures.staffUserId(), "X", "transfer", 0, Map.of()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private ResultActions move(String path, String key, RequestPostProcessor who, long account, long amount, String ref)
            throws Exception {
        return mvc.perform(post(path)
                .with(who)
                .header(TransferController.IDEMPOTENCY_KEY, key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\": %d, \"amountPaise\": %d, \"bankReference\": \"%s\"}"
                        .formatted(account, amount, ref)));
    }

    private java.util.List<AuditRow> auditRows(String bankReference) {
        return jdbc.sql("""
                        SELECT actor_user_id, action, entity, entity_id, detail->>'bankReference' AS ref,
                               (detail->>'amountPaise')::bigint AS amount
                        FROM audit_log WHERE detail->>'bankReference' = :ref ORDER BY id
                        """)
                .param("ref", bankReference)
                .query((rs, n) -> new AuditRow(
                        rs.getLong("actor_user_id"),
                        rs.getString("action"),
                        rs.getString("entity"),
                        rs.getLong("entity_id"),
                        rs.getString("ref"),
                        rs.getLong("amount")))
                .list();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private static String ref() {
        return "BANK-" + UUID.randomUUID();
    }
}
