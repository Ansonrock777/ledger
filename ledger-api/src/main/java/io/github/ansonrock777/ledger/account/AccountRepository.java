package io.github.ansonrock777.ledger.account;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

    /** One row of the accounts table. Amounts are paise. */
    public record Account(long id, Long ownerUserId, String type, long balance, long entrySeq, Instant createdAt) {

        public boolean isOutside() {
            return type.equals("OUTSIDE");
        }
    }

    /** One line of an account's history: an entry plus the kind of transfer it belongs to. */
    public record EntryRow(
            long seq, long transferId, String kind, long amountPaise, long balanceAfterPaise, Instant createdAt) {}

    private final JdbcClient jdbc;

    public AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long create(long ownerUserId) {
        return jdbc.sql("INSERT INTO accounts (owner_user_id, type) VALUES (:owner, 'USER') RETURNING id")
                .param("owner", ownerUserId)
                .query(Long.class)
                .single();
    }

    public Optional<Account> find(long id) {
        return jdbc.sql("SELECT id, owner_user_id, type, balance, entry_seq, created_at FROM accounts WHERE id = :id")
                .param("id", id)
                .query((rs, n) -> new Account(
                        rs.getLong("id"),
                        (Long) rs.getObject("owner_user_id"),
                        rs.getString("type"),
                        rs.getLong("balance"),
                        rs.getLong("entry_seq"),
                        rs.getObject("created_at", java.time.OffsetDateTime.class)
                                .toInstant()))
                .optional();
    }

    /**
     * Keyset paging (M4.4): "entries after seq N", using the (account_id, seq) unique index. Unlike
     * OFFSET, the database never reads and throws away the earlier pages, and a new entry arriving
     * between two page requests cannot shift rows into the wrong page.
     */
    public List<EntryRow> entries(long accountId, long afterSeq, int limit) {
        return jdbc.sql("""
                        SELECT e.seq, e.transfer_id, t.kind, e.amount, e.balance_after, e.created_at
                        FROM entries e JOIN transfers t ON t.id = e.transfer_id
                        WHERE e.account_id = :a AND e.seq > :after
                        ORDER BY e.seq
                        LIMIT :limit
                        """)
                .param("a", accountId)
                .param("after", afterSeq)
                .param("limit", limit)
                .query((rs, n) -> new EntryRow(
                        rs.getLong("seq"),
                        rs.getLong("transfer_id"),
                        rs.getString("kind"),
                        rs.getLong("amount"),
                        rs.getLong("balance_after"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    /**
     * Balance at an instant: balance_after of the last entry with created_at <= at, else 0. The
     * (account_id, created_at) index is walked backwards and stops at the first row (LIMIT 1);
     * seq breaks ties between entries at the same instant (the later one wins).
     */
    public long balanceAt(long accountId, Instant at) {
        return jdbc.sql("""
                        SELECT balance_after FROM entries
                        WHERE account_id = :a AND created_at <= :at
                        ORDER BY created_at DESC, seq DESC
                        LIMIT 1
                        """)
                .param("a", accountId)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .optional()
                .orElse(0L);
    }

    /** The single OUTSIDE account (a partial unique index guarantees there is exactly one). */
    public long outsideId() {
        return jdbc.sql("SELECT id FROM accounts WHERE type = 'OUTSIDE'")
                .query(Long.class)
                .single();
    }

    /** Accounts belong to customers only: true if the user exists and has role USER. */
    public boolean isCustomer(long userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE id = :id AND role = 'USER')")
                .param("id", userId)
                .query(Boolean.class)
                .single();
    }
}
