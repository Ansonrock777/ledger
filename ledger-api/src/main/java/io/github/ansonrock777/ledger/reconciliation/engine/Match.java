package io.github.ansonrock777.ledger.reconciliation.engine;

import java.util.List;

/** One bank line paired with one or more entries. {@code suggested}: a human must confirm it. */
public record Match(Rule rule, boolean suggested, long lineId, List<Long> entryIds) {

    public Match {
        entryIds = List.copyOf(entryIds);
    }
}
