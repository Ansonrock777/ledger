package io.github.ansonrock777.ledger.reconciliation.engine;

/**
 * Engine knobs. {@code dateWindowDays}: how far a bank value date may be from the booking date
 * (AMOUNT_DATE, GROUP). {@code maxEditDistance}: FUZZY_REF threshold. Group caps keep backtracking
 * small: at most {@code maxGroupCandidates} entries, groups of at most {@code maxGroupSize}.
 */
public record Settings(int dateWindowDays, int maxEditDistance, int maxGroupCandidates, int maxGroupSize) {

    public static final Settings DEFAULTS = new Settings(3, 2, 20, 5);

    public Settings {
        if (dateWindowDays < 0 || maxEditDistance < 0 || maxGroupCandidates < 1 || maxGroupSize < 2) {
            throw new IllegalArgumentException("invalid engine settings");
        }
    }
}
