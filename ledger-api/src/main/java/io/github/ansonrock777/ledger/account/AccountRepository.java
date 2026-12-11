package io.github.ansonrock777.ledger.account;

import java.time.Instant;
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
