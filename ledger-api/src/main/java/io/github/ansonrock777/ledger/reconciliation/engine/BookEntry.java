package io.github.ansonrock777.ledger.reconciliation.engine;

import java.time.LocalDate;

/**
 * One unmatched ledger entry on the OUTSIDE account (a deposit or a withdrawal), already turned
 * into the bank's view: {@code amount = -(OUTSIDE entry amount)}, so a deposit is plus, like the
 * money arriving at the bank. {@code date} is the day it was booked (Asia/Kolkata).
 */
public record BookEntry(long id, LocalDate date, long amount, String reference) {}
