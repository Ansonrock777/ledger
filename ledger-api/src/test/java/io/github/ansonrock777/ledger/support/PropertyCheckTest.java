package io.github.ansonrock777.ledger.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Self-test for the property helper: it runs every try, reports a replayable seed, and is deterministic. */
class PropertyCheckTest {

    private static final Function<RandomGenerator, Integer> SMALL_INT = r -> r.nextInt(0, 1000);

    @Test
    void passingPropertyRunsEveryTry() {
        List<Integer> seen = new ArrayList<>();
        PropertyCheck.forAll("collects", 42L, 200, SMALL_INT, seen::add);
        assertThat(seen).hasSize(200);
        assertThat(new HashSet<>(seen)).as("each try gets a different input").hasSizeGreaterThan(100);
    }

    @Test
    void systemPropertiesChooseSeedAndTries() {
        List<Integer> viaProperties = new ArrayList<>();
        List<Integer> explicit = new ArrayList<>();
        System.setProperty("prop.seed", "99");
        System.setProperty("prop.tries", "17");
        try {
            PropertyCheck.forAll("from -D", SMALL_INT, viaProperties::add);
        } finally {
            System.clearProperty("prop.seed");
            System.clearProperty("prop.tries");
        }
        PropertyCheck.forAll("explicit", 99L, 17, SMALL_INT, explicit::add);
        assertThat(viaProperties).hasSize(17).isEqualTo(explicit);
    }

    @Test
    void crashingGeneratorStillReportsItsSeed() {
        assertThatThrownBy(() -> PropertyCheck.forAll(
                        "bad generator",
                        5L,
                        3,
                        r -> {
                            throw new IllegalStateException("generator broke");
                        },
                        x -> {}))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("(generator failed)")
                .hasMessageContaining("case seed: 5")
                .hasMessageContaining("generator broke");
    }

    @Test
    void sameSeedGivesSameInputs() {
        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();
        PropertyCheck.forAll("a", 7L, 50, SMALL_INT, first::add);
        PropertyCheck.forAll("b", 7L, 50, SMALL_INT, second::add);
        assertThat(first).isEqualTo(second);
    }

    @Test
    void failureReportsInputAndAReplayableCaseSeed() {
        Throwable failure = catchFailure(() -> PropertyCheck.forAll(
                "below 900", 1L, 500, SMALL_INT, n -> assertThat(n).isLessThan(900)));

        String message = failure.getMessage();
        assertThat(message).contains("Property 'below 900' failed").contains("run seed: 1");

        Matcher input = Pattern.compile("input: (\\d+)").matcher(message);
        Matcher caseSeed = Pattern.compile("case seed: (-?\\d+)").matcher(message);
        assertThat(input.find()).isTrue();
        assertThat(caseSeed.find()).isTrue();
        int failingInput = Integer.parseInt(input.group(1));
        assertThat(failingInput).isGreaterThanOrEqualTo(900);

        // Replaying the case seed rebuilds exactly the failing input.
        int replayed = SMALL_INT.apply(PropertyCheck.random(Long.parseLong(caseSeed.group(1))));
        assertThat(replayed).isEqualTo(failingInput);
    }

    @Test
    void runtimeExceptionsAlsoCountAsFailures() {
        assertThatThrownBy(() -> PropertyCheck.forAll("throws", 3L, 5, SMALL_INT, n -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("boom")
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsZeroTries() {
        assertThatThrownBy(() -> PropertyCheck.forAll("none", 1L, 0, SMALL_INT, n -> {}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Throwable catchFailure(Runnable run) {
        try {
            run.run();
        } catch (AssertionError e) {
            return e;
        }
        throw new AssertionError("expected the property to fail");
    }
}
