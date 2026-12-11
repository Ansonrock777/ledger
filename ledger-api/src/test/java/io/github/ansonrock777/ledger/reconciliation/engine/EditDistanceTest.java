package io.github.ansonrock777.ledger.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/** M6.2: Levenshtein distance, 2D table and rolling row, by hand and by property. */
class EditDistanceTest {

    @Test
    void handTracedCases() {
        // INV1032 -> INV1023: substitute 3->2 and 2->3 (two edits), see docs/EXPLAIN-BACK.md M6.
        assertThat(EditDistance.table("INV1032", "INV1023")).isEqualTo(2);
        assertThat(EditDistance.table("INV1023", "INV1024")).isEqualTo(1);
        assertThat(EditDistance.table("KITTEN", "SITTING")).isEqualTo(3);
        assertThat(EditDistance.table("", "ABC")).isEqualTo(3);
        assertThat(EditDistance.table("ABC", "")).isEqualTo(3);
        assertThat(EditDistance.table("", "")).isZero();
        assertThat(EditDistance.table("FLAW", "LAWN")).isEqualTo(2);
        assertThat(EditDistance.rolling("INV1032", "INV1023")).isEqualTo(2);
        assertThat(EditDistance.rolling("SITTING", "KITTEN")).isEqualTo(3);
    }

    record Three(String a, String b, String c) {}

    /** Short strings over a 3-letter alphabet: lots of overlap, so the interesting cases happen often. */
    private static String word(RandomGenerator r) {
        StringBuilder s = new StringBuilder();
        int n = r.nextInt(0, 9);
        for (int i = 0; i < n; i++) {
            s.append("ABC".charAt(r.nextInt(3)));
        }
        return s.toString();
    }

    @Test
    void properties() {
        PropertyCheck.forAll("edit distance properties", r -> new Three(word(r), word(r), word(r)), t -> {
            int ab = EditDistance.table(t.a(), t.b());
            assertThat(EditDistance.rolling(t.a(), t.b())).as("rolling = table").isEqualTo(ab);
            assertThat(EditDistance.table(t.b(), t.a())).as("symmetric").isEqualTo(ab);
            assertThat(ab == 0).as("zero only for equal strings").isEqualTo(t.a().equals(t.b()));
            assertThat(ab)
                    .as("never more than the longer length")
                    .isLessThanOrEqualTo(Math.max(t.a().length(), t.b().length()));
            assertThat(ab)
                    .as("at least the length difference")
                    .isGreaterThanOrEqualTo(Math.abs(t.a().length() - t.b().length()));
            assertThat(ab)
                    .as("triangle inequality")
                    .isLessThanOrEqualTo(EditDistance.table(t.a(), t.c()) + EditDistance.table(t.c(), t.b()));
        });
    }
}
