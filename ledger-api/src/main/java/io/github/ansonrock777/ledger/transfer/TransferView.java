package io.github.ansonrock777.ledger.transfer;

import java.time.Instant;
import java.util.List;

/** A posted transfer and its entries, as the API returns it (amounts in paise). */
public record TransferView(
        long id,
        String kind,
        long fromAccountId,
        long toAccountId,
        long amountPaise,
        String bankReference,
        String memo,
        Long reversesTransferId,
        Instant createdAt,
        List<EntryView> entries) {

    public record EntryView(long accountId, long amountPaise, long balanceAfterPaise, long seq, Instant createdAt) {}
}
