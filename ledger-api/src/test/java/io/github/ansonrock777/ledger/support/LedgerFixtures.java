package io.github.ansonrock777.ledger.support;

import io.github.ansonrock777.ledger.security.LedgerUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Test data through plain SQL, as ledger_app. Every test makes fresh users and accounts (rows can
 * never be deleted, BUILD-PROMPT 5.5). Posting keeps the ledger consistent (balanced entries,
 * cached balances, entry numbers), so whole-database integrity checks hold across tests.
 */
public class LedgerFixtures {

    private static final PasswordEncoder TEST_ENCODER = new BCryptPasswordEncoder(4);

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private volatile Long staffUserId;

    public LedgerFixtures(JdbcClient jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    public long newUser(String role) {
        return insertUser(role.toLowerCase() + "-" + UUID.randomUUID(), "not-a-real-hash", role);
    }

    /** A user who can log in with HTTP Basic (real BCrypt hash, low cost to keep tests fast). */
    public long newUser(String role, String username, String password) {
        return insertUser(username, TEST_ENCODER.encode(password), role);
    }

    private long insertUser(String username, String hash, String role) {
        return jdbc.sql("INSERT INTO users (username, password_hash, role) VALUES (:u, :h, :r) RETURNING id")
                .param("u", username)
                .param("h", hash)
                .param("r", role)
                .query(Long.class)
                .single();
    }

    /** Logged in as this user, skipping the password check (SecurityTest covers real Basic logins). */
    public RequestPostProcessor as(long userId) {
        LedgerUser u = jdbc.sql("SELECT id, username, password_hash, role FROM users WHERE id = :id")
                .param("id", userId)
                .query((rs, n) -> new LedgerUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("role")))
                .single();
        return SecurityMockMvcRequestPostProcessors.user(u);
    }

    public RequestPostProcessor asOwnerOf(long accountId) {
        return as(ownerOf(accountId));
    }

    public RequestPostProcessor asStaff() {
        return as(staffUserId());
    }

    /** A new USER with one empty account; returns the account id. */
    public long newUserAccount() {
        long owner = newUser("USER");
        return jdbc.sql("INSERT INTO accounts (owner_user_id, type) VALUES (:o, 'USER') RETURNING id")
                .param("o", owner)
                .query(Long.class)
                .single();
    }

    public long outsideAccountId() {
        return jdbc.sql("SELECT id FROM accounts WHERE type = 'OUTSIDE'")
                .query(Long.class)
                .single();
    }

    public long balance(long accountId) {
        return jdbc.sql("SELECT balance FROM accounts WHERE id = :id")
                .param("id", accountId)
                .query(Long.class)
                .single();
    }

    /** Money in from OUTSIDE (a deposit), posted correctly. Returns the transfer id. */
    public long deposit(long accountId, long paise) {
        return post("DEPOSIT", outsideAccountId(), accountId, paise, "BANK-" + UUID.randomUUID());
    }

    /** A deposit or withdrawal with a chosen bank reference (reconciliation tests). Returns the transfer id. */
    public long bankMove(String kind, long accountId, long paise, String bankReference) {
        long outside = outsideAccountId();
        return kind.equals("DEPOSIT")
                ? post("DEPOSIT", outside, accountId, paise, bankReference)
                : post("WITHDRAWAL", accountId, outside, paise, bankReference);
    }

    /** The OUTSIDE account's entry of a deposit or withdrawal: what reconciliation matches. */
    public long outsideEntryOf(long transferId) {
        return jdbc.sql("""
                        SELECT e.id FROM entries e JOIN accounts a ON a.id = e.account_id
                        WHERE e.transfer_id = :t AND a.type = 'OUTSIDE'
                        """).param("t", transferId).query(Long.class).single();
    }

    /** A user-to-user transfer, posted correctly. Returns the transfer id. */
    public long transfer(long fromAccountId, long toAccountId, long paise) {
        return post("TRANSFER", fromAccountId, toAccountId, paise, null);
    }

    /** Inserts only the transfer row (no entries); callers add entries themselves inside {@code tx}. */
    public long insertTransferRow(String kind, String bankReference) {
        return jdbc.sql("""
                        INSERT INTO transfers (kind, initiated_by, idempotency_key, request_hash, bank_reference)
                        VALUES (:kind, :by, :key, :hash, :ref)
                        RETURNING id
                        """)
                .param("kind", kind)
                .param("by", staffUserId())
                .param("key", UUID.randomUUID().toString())
                .param("hash", sha256Hex(UUID.randomUUID().toString()))
                .param("ref", bankReference)
                .query(Long.class)
                .single();
    }

    /** Inserts one entry with the next sequence number and updates the cached balance. */
    public void insertEntry(long transferId, long accountId, long amount) {
        insertEntry(transferId, accountId, amount, null);
    }

    /**
     * A user-to-user transfer whose entries carry a chosen created_at (as-of tests). Keep the times
     * non-decreasing per account and later than the accounts' earlier entries (the integrity rule).
     */
    public long transferAt(long fromAccountId, long toAccountId, long paise, Instant createdAt) {
        return tx.execute(status -> {
            long transferId = insertTransferRow("TRANSFER", null);
            for (long id : List.of(Math.min(fromAccountId, toAccountId), Math.max(fromAccountId, toAccountId))) {
                insertEntry(transferId, id, id == fromAccountId ? -paise : paise, createdAt);
            }
            return transferId;
        });
    }

    private void insertEntry(long transferId, long accountId, long amount, Instant createdAt) {
        record Account(long balance, long entrySeq) {}
        Account a = jdbc.sql("SELECT balance, entry_seq FROM accounts WHERE id = :id FOR UPDATE")
                .param("id", accountId)
                .query((rs, n) -> new Account(rs.getLong("balance"), rs.getLong("entry_seq")))
                .single();
        long balanceAfter = a.balance() + amount;
        long seq = a.entrySeq() + 1;
        jdbc.sql("""
                        INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq, created_at)
                        VALUES (:t, :a, :amount, :after, :seq, COALESCE(CAST(:at AS timestamptz), GREATEST(clock_timestamp(),
                                    (SELECT p.created_at FROM entries p WHERE p.account_id = :a AND p.seq = :seq - 1))))
                        """)
                .param("at", createdAt == null ? null : createdAt.atOffset(ZoneOffset.UTC))
                .param("t", transferId)
                .param("a", accountId)
                .param("amount", amount)
                .param("after", balanceAfter)
                .param("seq", seq)
                .update();
        jdbc.sql("UPDATE accounts SET balance = :b, entry_seq = :s WHERE id = :id")
                .param("b", balanceAfter)
                .param("s", seq)
                .param("id", accountId)
                .update();
    }

    private long post(String kind, long from, long to, long paise, String bankReference) {
        return tx.execute(status -> {
            long transferId = insertTransferRow(kind, bankReference);
            // Lock in id order, like the real transfer path, so fixtures never deadlock each other.
            for (long id : List.of(Math.min(from, to), Math.max(from, to))) {
                insertEntry(transferId, id, id == from ? -paise : paise);
            }
            return transferId;
        });
    }

    public long staffUserId() {
        Long id = staffUserId;
        if (id == null) {
            synchronized (this) {
                if (staffUserId == null) {
                    // Own committed transaction: if the first caller's transaction rolls back,
                    // the cached id must still point at a real row.
                    TransactionTemplate own = new TransactionTemplate(tx.getTransactionManager());
                    own.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    staffUserId = own.execute(status -> newUser("STAFF"));
                }
                id = staffUserId;
            }
        }
        return id;
    }

    /** The user who owns an account (needed as initiated_by when calling the service directly). */
    public long ownerOf(long accountId) {
        return jdbc.sql("SELECT owner_user_id FROM accounts WHERE id = :id")
                .param("id", accountId)
                .query(Long.class)
                .single();
    }

    /**
     * Problems with one account's books, or an empty list: cached balance must equal the sum of its
     * entries and the last balance_after; entry numbers must run 1..n with no gap; no USER entry
     * may leave a negative balance.
     */
    public List<String> accountProblems(long accountId) {
        record Books(
                long balance,
                long entrySeq,
                String type,
                long sum,
                long count,
                long maxSeq,
                Long lastAfter,
                long negatives) {}
        Books b = jdbc.sql("""
                        SELECT a.balance, a.entry_seq, a.type,
                               coalesce(sum(e.amount), 0) AS sum, count(e.id) AS count, coalesce(max(e.seq), 0) AS max_seq,
                               (SELECT balance_after FROM entries WHERE account_id = a.id ORDER BY seq DESC LIMIT 1) AS last_after,
                               count(*) FILTER (WHERE e.balance_after < 0) AS negatives
                        FROM accounts a LEFT JOIN entries e ON e.account_id = a.id
                        WHERE a.id = :id
                        GROUP BY a.id
                        """)
                .param("id", accountId)
                .query((rs, n) -> new Books(
                        rs.getLong("balance"),
                        rs.getLong("entry_seq"),
                        rs.getString("type"),
                        rs.getLong("sum"),
                        rs.getLong("count"),
                        rs.getLong("max_seq"),
                        (Long) rs.getObject("last_after"),
                        rs.getLong("negatives")))
                .single();
        List<String> problems = new java.util.ArrayList<>();
        if (b.balance() != b.sum()) {
            problems.add("balance %d != sum of entries %d".formatted(b.balance(), b.sum()));
        }
        if (b.lastAfter() != null && b.lastAfter() != b.balance()) {
            problems.add("last balance_after %d != balance %d".formatted(b.lastAfter(), b.balance()));
        }
        if (b.count() != b.maxSeq() || b.entrySeq() != b.count()) {
            problems.add("entries %d, max seq %d, entry_seq %d".formatted(b.count(), b.maxSeq(), b.entrySeq()));
        }
        if (b.type().equals("USER") && b.negatives() > 0) {
            problems.add("%d entries left a negative balance".formatted(b.negatives()));
        }
        return problems;
    }

    public static String sha256Hex(String s) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
