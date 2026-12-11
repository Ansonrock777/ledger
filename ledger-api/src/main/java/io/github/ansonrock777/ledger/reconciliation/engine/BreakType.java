package io.github.ansonrock777.ledger.reconciliation.engine;

/** Why something could not be matched (BUILD-PROMPT 9.3 step 5). */
public enum BreakType {
    MISSING_IN_LEDGER,
    MISSING_AT_BANK,
    AMOUNT_MISMATCH,
    DUPLICATE_BANK_LINE,
    AMBIGUOUS_GROUP
}
