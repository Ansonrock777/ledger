package io.github.ansonrock777.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** The crash hook can only ever fire with the fault-test profile on (BUILD-PROMPT 6.3, T4). */
class CrashPointsTest {

    @Test
    void inertWithoutTheFaultTestProfileEvenIfAPointIsNamed() {
        CrashPoints points = new CrashPoints(new MockEnvironment(), CrashPoints.BEFORE_COMMIT);
        assertThat(points.armed()).isFalse();
        points.afterEntriesBeforeCommit(); // would halt this JVM if armed
        points.afterCommitBeforeReply();
    }

    @Test
    void armedOnlyWithTheProfileAndAPoint() {
        MockEnvironment faultProfile = new MockEnvironment();
        faultProfile.setActiveProfiles("fault-test");
        assertThat(new CrashPoints(faultProfile, "").armed()).isFalse();
        assertThat(new CrashPoints(faultProfile, CrashPoints.AFTER_COMMIT).armed())
                .isTrue();
    }
}
