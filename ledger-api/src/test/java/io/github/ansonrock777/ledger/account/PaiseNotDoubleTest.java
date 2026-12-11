package io.github.ansonrock777.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Why money is stored as whole paise in a long, never as a double (BUILD-PROMPT 9.1).
 * A double is binary: 0.1 has no exact binary form, so small errors appear and add up.
 */
class PaiseNotDoubleTest {

    @Test
    void doubleCannotAddTenPaiseAndTwentyPaiseExactly() {
        double rupees = 0.1 + 0.2;
        assertThat(rupees).isNotEqualTo(0.3);
        assertThat(rupees).isEqualTo(0.30000000000000004);
    }

    @Test
    void addingTenPaiseTenTimesInDoubleIsNotOneRupee() {
        double total = 0;
        for (int i = 0; i < 10; i++) {
            total += 0.10;
        }
        assertThat(total).isNotEqualTo(1.0);
    }

    @Test
    void wholePaiseInALongAreAlwaysExact() {
        long paise = 10 + 20;
        assertThat(paise).isEqualTo(30);

        long total = 0;
        for (int i = 0; i < 10; i++) {
            total += 10;
        }
        assertThat(total).isEqualTo(100); // exactly one rupee
    }

    @Test
    void aLongHoldsFarMoreMoneyThanThisLedgerWillSee() {
        // Long.MAX_VALUE paise is about 92 lakh crore crore rupees: overflow is not a practical risk,
        // but Math.addExact turns it into an error instead of a silent wrap-around.
        assertThat(Long.MAX_VALUE / 100).isGreaterThan(90_000_000_000_000_000L);
    }
}
