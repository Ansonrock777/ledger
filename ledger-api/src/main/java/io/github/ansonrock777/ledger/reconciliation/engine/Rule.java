package io.github.ansonrock777.ledger.reconciliation.engine;

/** How a match was found, surest first (BUILD-PROMPT 9.3). */
public enum Rule {
    EXACT,
    AMOUNT_DATE,
    FUZZY_REF,
    GROUP
}
