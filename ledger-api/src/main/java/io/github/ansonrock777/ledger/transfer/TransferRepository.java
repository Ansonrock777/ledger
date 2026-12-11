package io.github.ansonrock777.ledger.transfer;

import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.transfer.TransferView.EntryView;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Every SQL statement of the money path, in plain sight. Parameterised only. */
@Repository
class TransferRepository {

    record StoredKey(long transferId, String requestHash) {}

    private final JdbcClient jdbc;

    TransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts the transfer row unless this user already used this idempotency key. If another
     * transaction is inserting the same key right now, Postgres makes this statement wait until
     * that transaction ends: then it inserts (other one rolled back) or does nothing (committed).
     */
    Optional<Long> insertIfNewKey(Posting p) {
        return jdbc.sql("""
                        INSERT INTO transfers
                            (kind, initiated_by, idempotency_key, request_hash, bank_reference, memo, reverses_transfer_id)
                        VALUES (:kind, :by, :key, :hash, :ref, :memo, :reverses)
                        ON CONFLICT ON CONSTRAINT transfers_idempotency DO NOTHING
                        RETURNING id
                        """)
                .param("kind", p.kind())
                .param("by", p.initiatedBy())
                .param("key", p.idempotencyKey())
                .param("hash", p.requestHash())
                .param("ref", p.bankReference())
                .param("memo", p.memo())
                .param("reverses", p.reversesTransferId())
                .query(Long.class)
                .optional();
    }

    StoredKey findByKey(long initiatedBy, String idempotencyKey) {
        return jdbc.sql("SELECT id, request_hash FROM transfers WHERE initiated_by = :by AND idempotency_key = :key")
                .param("by", initiatedBy)
                .param("key", idempotencyKey)
                .query((rs, n) -> new StoredKey(rs.getLong("id"), rs.getString("request_hash")))
                .single();
    }

    /**
     * Reads both accounts. M2 version: a plain read with NO row lock. Two concurrent transfers can
     * both read the same balance and both write "balance - amount" (lost update). M3.1 fixes this.
     */
    List<Account> readAccounts(long a, long b) {
        return jdbc.sql("""
                        SELECT id, owner_user_id, type, balance, entry_seq, created_at
                        FROM accounts WHERE id IN (:a, :b)
                        """)
                .param("a", a)
                .param("b", b)
                .query(TransferRepository::account)
                .list();
    }

    void insertEntry(long transferId, long accountId, long amount, long balanceAfter, long seq) {
        jdbc.sql("""
                        INSERT INTO entries (transfer_id, account_id, amount, balance_after, seq)
                        VALUES (:t, :a, :amount, :after, :seq)
                        """)
                .param("t", transferId)
                .param("a", accountId)
                .param("amount", amount)
                .param("after", balanceAfter)
                .param("seq", seq)
                .update();
    }

    void updateAccount(long accountId, long balance, long entrySeq) {
        jdbc.sql("UPDATE accounts SET balance = :balance, entry_seq = :seq WHERE id = :id")
                .param("balance", balance)
                .param("seq", entrySeq)
                .param("id", accountId)
                .update();
    }

    Optional<TransferView> load(long transferId) {
        record Row(long id, String kind, String ref, String memo, Long reverses, Instant createdAt) {}
        Optional<Row> row = jdbc.sql("""
                        SELECT id, kind, bank_reference, memo, reverses_transfer_id, created_at
                        FROM transfers WHERE id = :id
                        """)
                .param("id", transferId)
                .query((rs, n) -> new Row(
                        rs.getLong("id"),
                        rs.getString("kind"),
                        rs.getString("bank_reference"),
                        rs.getString("memo"),
                        (Long) rs.getObject("reverses_transfer_id"),
                        instant(rs, "created_at")))
                .optional();
        return row.map(r -> {
            List<EntryView> entries = jdbc.sql("""
                            SELECT account_id, amount, balance_after, seq, created_at
                            FROM entries WHERE transfer_id = :id ORDER BY amount, account_id
                            """)
                    .param("id", transferId)
                    .query((rs, n) -> new EntryView(
                            rs.getLong("account_id"),
                            rs.getLong("amount"),
                            rs.getLong("balance_after"),
                            rs.getLong("seq"),
                            instant(rs, "created_at")))
                    .list();
            // Entries are ordered by amount: the money-out (negative) entry comes first.
            EntryView out = entries.getFirst();
            EntryView in = entries.getLast();
            return new TransferView(
                    r.id(),
                    r.kind(),
                    out.accountId(),
                    in.accountId(),
                    in.amountPaise(),
                    r.ref(),
                    r.memo(),
                    r.reverses(),
                    r.createdAt(),
                    entries);
        });
    }

    private static Account account(ResultSet rs, int rowNum) throws SQLException {
        return new Account(
                rs.getLong("id"),
                (Long) rs.getObject("owner_user_id"),
                rs.getString("type"),
                rs.getLong("balance"),
                rs.getLong("entry_seq"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }
}
