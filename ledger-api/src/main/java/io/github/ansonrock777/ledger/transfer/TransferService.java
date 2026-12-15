package io.github.ansonrock777.ledger.transfer;

import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.audit.AuditLog;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.transfer.TransferRepository.StoredKey;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Posts money movements (BUILD-PROMPT 6.1). One database transaction per posting: either the
 * transfer row, both entries and both balances are saved together, or nothing is.
 */
@Service
public class TransferService {

    /** The posted (or replayed) transfer; {@code replayed} is true for a repeat of an earlier request. */
    public record PostResult(TransferView transfer, boolean replayed) {}

    /** What the audit row says about a staff posting (stored as JSON). */
    record AuditDetail(
            long fromAccountId, long toAccountId, long amountPaise, String bankReference, Long reversesTransferId) {}

    /**
     * The biggest single movement: 15 digits, like one statement line (StatementCsv). It keeps balances
     * far from overflowing BIGINT, and every amount exact in JavaScript (below 2^53).
     */
    static final long MAX_AMOUNT_PAISE = 999_999_999_999_999L;

    static final String ALREADY_REVERSED = "Already reversed";

    private final TransferRepository repo;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final MeterRegistry meters;
    private final Counter replays;
    private final CrashPoints crashPoints;

    TransferService(
            TransferRepository repo,
            AuditLog audit,
            TransactionTemplate tx,
            MeterRegistry meters,
            CrashPoints crashPoints) {
        this.repo = repo;
        this.audit = audit;
        this.tx = tx;
        this.meters = meters;
        this.crashPoints = crashPoints;
        this.replays = Counter.builder("idempotent_replays")
                .description("Requests answered from a stored result (same Idempotency-Key, same request)")
                .register(meters);
    }

    @Transactional
    public PostResult post(Posting p) {
        // Step 2: validate the parts that need no database.
        if (p.amountPaise() <= 0 || p.amountPaise() > MAX_AMOUNT_PAISE) {
            throw ApiProblem.badRequest(
                    "amountPaise must be a whole number of paise from 1 to %d.".formatted(MAX_AMOUNT_PAISE));
        }
        if (p.fromAccountId() == p.toAccountId()) {
            throw ApiProblem.badRequest("fromAccountId and toAccountId must be different accounts.");
        }

        // Steps 4-5: idempotency. The unique (initiated_by, idempotency_key) index decides.
        Optional<Long> inserted;
        try {
            inserted = repo.insertIfNewKey(p);
        } catch (DuplicateKeyException e) {
            // Only the reverse-once index can fire here (the idempotency index is ON CONFLICT). A
            // concurrent reversal with another key waits on that index, then lands here: 409.
            if (p.reversesTransferId() != null && String.valueOf(e.getMessage()).contains("transfers_reverse_once")) {
                throw new ApiProblem(
                        HttpStatus.CONFLICT,
                        ALREADY_REVERSED,
                        "Transfer %d has already been reversed.".formatted(p.reversesTransferId()));
            }
            throw e;
        }
        if (inserted.isEmpty()) {
            StoredKey stored = repo.findByKey(p.initiatedBy(), p.idempotencyKey());
            if (!stored.requestHash().equals(p.requestHash())) {
                throw ApiProblem.conflict(
                        "This Idempotency-Key was already used for a different request. Use a new key.");
            }
            replays.increment();
            return new PostResult(loaded(stored.transferId()), true);
        }
        long transferId = inserted.get();
        // Counted only once the COMMIT succeeded: a rolled-back posting moved no money.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                Counter.builder("transfers_posted")
                        .description("Postings committed, by kind")
                        .tag("kind", p.kind())
                        .register(meters)
                        .increment();
                crashPoints.afterCommitBeforeReply(); // T4 only; does nothing unless armed
            }
        });

        // Audit trail for staff postings, in this same transaction. Written before the checks below
        // on purpose: if one of them fails, the audit row rolls back with everything else.
        // (Keep it here: DepositWithdrawalTest.failedWithdrawalRollsBackItsAuditRowWithEverythingElse relies on it.)
        if (!p.kind().equals("TRANSFER")) {
            audit.record(
                    p.initiatedBy(),
                    p.kind(),
                    "transfer",
                    transferId,
                    new AuditDetail(
                            p.fromAccountId(),
                            p.toAccountId(),
                            p.amountPaise(),
                            p.bankReference(),
                            p.reversesTransferId()));
        }

        // Step 6: read both accounts (no lock yet: see TransferRepository.readAccounts).
        List<Account> rows = repo.readAccounts(p.fromAccountId(), p.toAccountId());
        Account from = find(rows, p.fromAccountId());
        Account to = find(rows, p.toAccountId());
        checkKind(p, from, to);

        // Step 7: enough money? OUTSIDE is the only account allowed below zero.
        if (!from.isOutside() && from.balance() < p.amountPaise()) {
            throw ApiProblem.unprocessable(
                    "Insufficient funds",
                    "Account %d does not have enough money for this transfer.".formatted(from.id()));
        }

        // Steps 8-9: two entries (-amount, +amount), next sequence numbers, new cached balances.
        long fromBalance = Math.subtractExact(from.balance(), p.amountPaise());
        long toBalance = Math.addExact(to.balance(), p.amountPaise());
        repo.insertEntry(transferId, from.id(), -p.amountPaise(), fromBalance, from.entrySeq() + 1);
        repo.insertEntry(transferId, to.id(), p.amountPaise(), toBalance, to.entrySeq() + 1);
        repo.updateAccount(from.id(), fromBalance, from.entrySeq() + 1);
        repo.updateAccount(to.id(), toBalance, to.entrySeq() + 1);

        crashPoints.afterEntriesBeforeCommit(); // T4 only; does nothing unless armed

        // Step 10 happens when this method returns: COMMIT, and the deferred zero-sum check runs.
        return new PostResult(loaded(transferId), false);
    }

    /**
     * Undoes a TRANSFER with a new REVERSAL (BUILD-PROMPT 6.2): the money goes back from the receiver
     * to the sender. History is never edited. Once only (unique index), and only if the receiver
     * still has the money (the normal funds check).
     *
     * <p>Not @Transactional itself: the posting runs in its own transaction (tx.execute), so that
     * after a reverse-once 409 a NEW transaction can look the key up (the failed one is aborted).
     */
    public PostResult reverse(long transferId, long staffUserId, String idempotencyKey) {
        TransferView original = repo.load(transferId)
                .orElseThrow(() -> ApiProblem.notFound("Transfer %d does not exist.".formatted(transferId)));
        if (!original.kind().equals("TRANSFER")) {
            throw ApiProblem.unprocessable(
                    "Cannot reverse",
                    "Only a TRANSFER can be reversed; transfer %d is a %s.".formatted(transferId, original.kind()));
        }
        Posting reversal = new Posting(
                "REVERSAL",
                original.toAccountId(),
                original.fromAccountId(),
                original.amountPaise(),
                staffUserId,
                idempotencyKey,
                null,
                null,
                transferId);
        try {
            return tx.execute(status -> post(reversal));
        } catch (ApiProblem e) {
            if (!e.title().equals(ALREADY_REVERSED)) {
                throw e;
            }
            // Two requests with the SAME key in the same instant can both pass the idempotency
            // check before either inserts; the loser then trips the reverse-once index. It is a
            // retry of the winner, so answer it as a replay (T1), not a 409.
            return tx.execute(status -> repo.findKey(staffUserId, idempotencyKey)
                    .filter(stored -> stored.requestHash().equals(reversal.requestHash()))
                    .map(stored -> new PostResult(loaded(stored.transferId()), true))
                    .orElseThrow(() -> e));
        }
    }

    private TransferView loaded(long transferId) {
        return repo.load(transferId)
                .orElseThrow(() ->
                        new IllegalStateException("transfer %d not found right after posting".formatted(transferId)));
    }

    private static Account find(List<Account> rows, long id) {
        return rows.stream()
                .filter(a -> a.id() == id)
                .findFirst()
                .orElseThrow(() -> ApiProblem.notFound("Account %d does not exist.".formatted(id)));
    }

    private static void checkKind(Posting p, Account from, Account to) {
        boolean ok = switch (p.kind()) {
            case "TRANSFER", "REVERSAL" -> !from.isOutside() && !to.isOutside();
            case "DEPOSIT" -> from.isOutside() && !to.isOutside();
            case "WITHDRAWAL" -> !from.isOutside() && to.isOutside();
            default -> false;
        };
        if (!ok) {
            throw ApiProblem.unprocessable(
                    "Wrong account type", "A %s cannot move money between these accounts.".formatted(p.kind()));
        }
    }
}
