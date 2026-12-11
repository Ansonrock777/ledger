package io.github.ansonrock777.ledger.reconciliation.engine;

import java.util.List;

/** What the engine decided. Every input line and entry appears at most once across both lists. */
public record Result(List<Match> matches, List<Break> breaks) {

    public Result {
        matches = List.copyOf(matches);
        breaks = List.copyOf(breaks);
    }
}
