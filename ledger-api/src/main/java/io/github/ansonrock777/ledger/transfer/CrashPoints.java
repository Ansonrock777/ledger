package io.github.ansonrock777.ledger.transfer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Test-only crash points for T4 (BUILD-PROMPT 6.3): halt the JVM at a chosen moment of a posting,
 * like a power cut. Inert unless BOTH the {@code fault-test} profile is active AND
 * {@code ledger.fault.point} names a point; the crash test starts the jar that way in its own
 * process. {@code Runtime.halt} skips shutdown hooks and finally blocks: nothing gets to tidy up.
 */
@Component
class CrashPoints {

    static final String BEFORE_COMMIT = "before-commit";
    static final String AFTER_COMMIT = "after-commit";
    static final int EXIT_CODE = 99;

    private final String point;

    CrashPoints(Environment env, @Value("${ledger.fault.point:}") String point) {
        this.point = env.matchesProfiles("fault-test") ? point : "";
    }

    /** After the entries and balances are written, before COMMIT. */
    void afterEntriesBeforeCommit() {
        haltIf(BEFORE_COMMIT);
    }

    /** After COMMIT, before the reply is sent. */
    void afterCommitBeforeReply() {
        haltIf(AFTER_COMMIT);
    }

    boolean armed() {
        return !point.isEmpty();
    }

    private void haltIf(String here) {
        if (point.equals(here)) {
            Runtime.getRuntime().halt(EXIT_CODE);
        }
    }
}
