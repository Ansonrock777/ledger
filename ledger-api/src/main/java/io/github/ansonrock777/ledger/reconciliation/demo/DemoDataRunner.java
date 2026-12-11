package io.github.ansonrock777.ledger.reconciliation.demo;

import io.github.ansonrock777.ledger.account.AccountRepository;
import io.github.ansonrock777.ledger.reconciliation.demo.ScenarioGenerator.Scenario;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Demo data for the dev database (profile {@code demo} only): books a generated scenario into a new
 * account for the demo user "asha" and writes the matching bank statement and its ground truth to
 * {@code ledger.demo.dir/seed-<seed>/}. Upload that statement.csv (UI or POST /statements), run a
 * reconciliation, and the break-review page has the planted problems to work on.
 */
@Component
@Profile("demo")
@Order(Ordered.LOWEST_PRECEDENCE) // after DevUserSeedRunner, which creates asha and staff
class DemoDataRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataRunner.class);

    private final ScenarioLoader loader;
    private final AccountRepository accounts;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final long seed;
    private final Path dir;

    DemoDataRunner(
            ScenarioLoader loader,
            AccountRepository accounts,
            JdbcClient jdbc,
            JsonMapper json,
            @Value("${ledger.demo.seed:20261211}") long seed,
            @Value("${ledger.demo.dir:demo-data}") String dir) {
        this.loader = loader;
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.json = json;
        this.seed = seed;
        this.dir = Path.of(dir);
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Optional<Long> asha = userId("asha");
        Optional<Long> staff = userId("staff");
        if (asha.isEmpty() || staff.isEmpty()) {
            log.error("Demo data not loaded: the demo users are missing (set LEDGER_SEED_* in .env first).");
            return;
        }
        if (count("SELECT count(*) FROM transfers WHERE idempotency_key LIKE :k", "demo-" + seed + "-%") > 0) {
            log.warn("Demo data for seed {} is already in the database; nothing to do.", seed);
            return;
        }
        // The ground truth assumes these are the only unmatched OUTSIDE entries around these dates.
        // An earlier demo seed that was never reconciled would join the candidate pools.
        long pending = count("""
                SELECT count(*) FROM transfers t JOIN entries e ON e.transfer_id = t.id
                JOIN accounts a ON a.id = e.account_id AND a.type = 'OUTSIDE'
                WHERE t.idempotency_key LIKE :k
                  AND NOT EXISTS (SELECT 1 FROM match_entries me WHERE me.entry_id = e.id AND NOT me.released)
                """, "demo-%");
        if (pending > 0) {
            log.warn(
                    "Demo data not loaded: {} entries of an earlier demo seed are still unmatched. "
                            + "Upload and reconcile that statement first.",
                    pending);
            return;
        }
        Scenario scenario = ScenarioGenerator.generate(seed, LocalDate.now(ZoneId.of("Asia/Kolkata")));
        // Files first: if writing fails, nothing is booked and a re-run starts clean.
        Path out = Files.createDirectories(dir.resolve("seed-" + seed));
        Files.writeString(out.resolve("statement.csv"), ScenarioGenerator.csv(scenario));
        Files.writeString(out.resolve("ground-truth.json"), json.writeValueAsString(scenario));
        long account = accounts.create(asha.get());
        loader.postLedger(scenario, account, staff.get(), "demo");
        log.info(
                "Demo data loaded: {} ledger movements into account {} (asha). Upload {} and run a reconciliation.",
                scenario.entries().size(),
                account,
                out.resolve("statement.csv").toAbsolutePath());
    }

    private long count(String sql, String keyPattern) {
        return jdbc.sql(sql).param("k", keyPattern).query(Long.class).single();
    }

    private Optional<Long> userId(String username) {
        return jdbc.sql("SELECT id FROM users WHERE username = :u")
                .param("u", username)
                .query(Long.class)
                .optional();
    }
}
