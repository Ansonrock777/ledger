package io.github.ansonrock777.ledger.integrity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The integrity check (BUILD-PROMPT 6.5): the cached balances must agree with the entries they
 * summarise. Each account's cached balance exists for speed; the entries are the truth. This job
 * recomputes the truth and reports every disagreement. Runs daily and on demand
 * ({@code GET /admin/integrity}).
 */
@Component
public class BalanceIntegrityJob {

    /** At most this many problems per rule are listed (the count of the first rule is what matters). */
    static final int MAX_PER_RULE = 50;

    public record Report(Instant checkedAt, boolean ok, List<String> problems) {}

    private static final Logger log = LoggerFactory.getLogger(BalanceIntegrityJob.class);

    private final JdbcClient jdbc;

    BalanceIntegrityJob(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Daily at 02:00 Kolkata time. In Project B a scheduler module replaces @Scheduled. Annotated
     * itself because daily() calls check() on {@code this}, which skips Spring's proxy, so the
     * annotation on check() would not apply (PR #11 review).
     */
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    void daily() {
        check();
    }

    /**
     * REPEATABLE READ: all five queries see ONE snapshot, so the report describes the ledger at a
     * single moment (each statement alone is consistent anyway; this keeps rules comparable, e.g.
     * a future rule that compares the results of two queries). Read-only: it never changes data.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report check() {
        // This scan grows with the ledger, so it gets more time than a request (30 s, application.yml).
        jdbc.sql("SET LOCAL statement_timeout = '10min'").update();
        List<String> problems = new ArrayList<>();

        // 1. Cached balance = sum of the account's entries.
        problems.addAll(jdbc.sql("""
                        SELECT a.id, a.balance, coalesce(sum(e.amount), 0) AS total
                        FROM accounts a LEFT JOIN entries e ON e.account_id = a.id
                        GROUP BY a.id
                        HAVING a.balance <> coalesce(sum(e.amount), 0)
                        ORDER BY a.id
                        LIMIT :max
                        """)
                .param("max", MAX_PER_RULE)
                .query((rs, n) -> "account %d: balance %d != sum of entries %d"
                        .formatted(rs.getLong("id"), rs.getLong("balance"), rs.getLong("total")))
                .list());

        // 2. Money is only moved, never created: all entries together sum to zero.
        long total = jdbc.sql("SELECT coalesce(sum(amount), 0) FROM entries")
                .query(Long.class)
                .single();
        if (total != 0) {
            problems.add("all entries sum to %d, not 0".formatted(total));
        }

        // 3. balance_after = running sum of the account's entries in seq order, and
        // 4. created_at never goes backwards as seq goes up (as-of queries rely on it, BUILD-PROMPT 5.5).
        problems.addAll(jdbc.sql("""
                        SELECT account_id, seq, balance_after, running, created_at, previous_at
                        FROM (SELECT account_id, seq, balance_after, created_at,
                                     sum(amount) OVER (PARTITION BY account_id ORDER BY seq) AS running,
                                     lag(created_at) OVER (PARTITION BY account_id ORDER BY seq) AS previous_at
                              FROM entries) e
                        WHERE balance_after <> running OR created_at < previous_at
                        ORDER BY account_id, seq
                        LIMIT :max
                        """)
                .param("max", MAX_PER_RULE)
                .query((rs, n) -> rs.getLong("balance_after") != rs.getLong("running")
                        ? "account %d seq %d: balance_after %d != running sum %d"
                                .formatted(
                                        rs.getLong("account_id"),
                                        rs.getLong("seq"),
                                        rs.getLong("balance_after"),
                                        rs.getLong("running"))
                        : "account %d seq %d: created_at is earlier than seq %d's"
                                .formatted(rs.getLong("account_id"), rs.getLong("seq"), rs.getLong("seq") - 1))
                .list());

        // 5. Entry numbers run 1..n with no gap, and entry_seq is the last one used.
        problems.addAll(jdbc.sql("""
                        SELECT a.id, a.entry_seq, count(e.id) AS n, coalesce(max(e.seq), 0) AS max_seq
                        FROM accounts a LEFT JOIN entries e ON e.account_id = a.id
                        GROUP BY a.id
                        HAVING a.entry_seq <> count(e.id) OR coalesce(max(e.seq), 0) <> count(e.id)
                        ORDER BY a.id
                        LIMIT :max
                        """)
                .param("max", MAX_PER_RULE)
                .query((rs, n) -> "account %d: %d entries, max seq %d, entry_seq %d"
                        .formatted(rs.getLong("id"), rs.getLong("n"), rs.getLong("max_seq"), rs.getLong("entry_seq")))
                .list());

        Report report = new Report(Instant.now(), problems.isEmpty(), List.copyOf(problems));
        if (report.ok()) {
            log.info("Integrity check passed");
        } else {
            log.error("Integrity check FAILED with {} problem(s): {}", problems.size(), problems);
        }
        return report;
    }
}
