package io.github.ansonrock777.ledger.reconciliation.engine;

import java.time.LocalDate;

/** One unmatched bank statement line. Amount in the bank's view: plus = money in. */
public record BankLine(long id, LocalDate valueDate, long amount, String reference) {}
