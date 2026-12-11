package io.github.ansonrock777.ledger.reconciliation.engine;

/** Something left over that a human must explain. One or both ids are set, depending on the type. */
public record Break(BreakType type, Long lineId, Long entryId) {}
