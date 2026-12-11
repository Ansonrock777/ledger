package io.github.ansonrock777.ledger.transfer;

/**
 * One money movement to post: {@code amountPaise} leaves {@code fromAccountId} and arrives in
 * {@code toAccountId}. Transfers, deposits, withdrawals and reversals are all postings.
 */
public record Posting(
        String kind,
        long fromAccountId,
        long toAccountId,
        long amountPaise,
        long initiatedBy,
        String idempotencyKey,
        String bankReference,
        String memo,
        Long reversesTransferId) {

    String requestHash() {
        return RequestHash.of(kind, fromAccountId, toAccountId, amountPaise, bankReference, reversesTransferId);
    }
}
