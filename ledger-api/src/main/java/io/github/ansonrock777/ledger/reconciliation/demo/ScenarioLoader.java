package io.github.ansonrock777.ledger.reconciliation.demo;

import io.github.ansonrock777.ledger.account.AccountRepository;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.PlannedEntry;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.Scenario;
import io.github.ansonrock777.ledger.transfer.Posting;
import io.github.ansonrock777.ledger.transfer.TransferService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Books a generated scenario's ledger side through the real posting path (same checks, locks,
 * audit rows as the API), so the demo and T8 exercise the real thing.
 */
@Component
public class ScenarioLoader {

    private final TransferService transfers;
    private final AccountRepository accounts;
    private final JdbcClient jdbc;

    ScenarioLoader(TransferService transfers, AccountRepository accounts, JdbcClient jdbc) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.jdbc = jdbc;
    }

    /**
     * Posts every planned entry as a deposit into, or withdrawal from, {@code customerAccountId},
     * initiated by {@code staffUserId}. Idempotency keys are {@code keyPrefix-seed-entryKey}, so a
     * repeat run replays instead of booking twice. Returns entry key -> OUTSIDE entry id.
     */
    public Map<String, Long> postLedger(Scenario scenario, long customerAccountId, long staffUserId, String keyPrefix) {
        long outside = accounts.outsideId();
        Map<String, Long> entryIds = new LinkedHashMap<>();
        for (PlannedEntry e : scenario.entries()) {
            boolean deposit = e.kind().equals("DEPOSIT");
            long transferId = transfers
                    .post(new Posting(
                            e.kind(),
                            deposit ? outside : customerAccountId,
                            deposit ? customerAccountId : outside,
                            e.amountPaise(),
                            staffUserId,
                            "%s-%d-%s".formatted(keyPrefix, scenario.seed(), e.key()),
                            e.bankReference(),
                            "generated: " + e.key(),
                            null))
                    .transfer()
                    .id();
            entryIds.put(e.key(), outsideEntry(transferId, outside));
        }
        return entryIds;
    }

    private long outsideEntry(long transferId, long outside) {
        return jdbc.sql("SELECT id FROM entries WHERE transfer_id = :t AND account_id = :o")
                .param("t", transferId)
                .param("o", outside)
                .query(Long.class)
                .single();
    }
}
