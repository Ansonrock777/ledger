package io.github.ansonrock777.ledger.support;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * A small seeded property-based test helper (instead of jqwik, see DECISIONS.md D-020).
 *
 * <p>A property is checked against many random inputs. Every input comes from a generator seeded
 * with {@code seed + tryIndex}, so any failure can be replayed exactly (on the same JDK major):
 *
 * <ul>
 *   <li>{@code "-Dprop.seed=<seed>"} repeats a whole run;
 *   <li>{@code "-Dprop.seed=<caseSeed>" "-Dprop.tries=1"} repeats just the failing input.
 * </ul>
 *
 * In PowerShell keep the quotes: unquoted {@code -Dprop.seed=1} is split at the dot.
 * Without {@code prop.seed} each run picks a fresh seed, so CI keeps exploring new inputs.
 */
public final class PropertyCheck {

    public static final int DEFAULT_TRIES = 500;
    // A fixed algorithm, never RandomGenerator.getDefault(), so a seed means the same numbers.
    private static final String ALGORITHM = "L64X128MixRandom";

    private PropertyCheck() {}

    /** Checks {@code property} on {@code prop.tries} (default 500) inputs; seed from {@code prop.seed} or random. */
    public static <T> void forAll(String name, Function<RandomGenerator, T> generator, Consumer<T> property) {
        long seed = Long.getLong("prop.seed", RandomGenerator.getDefault().nextLong());
        int tries = Integer.getInteger("prop.tries", DEFAULT_TRIES);
        forAll(name, seed, tries, generator, property);
    }

    /** Same as above with an explicit seed and number of tries. */
    public static <T> void forAll(
            String name, long seed, int tries, Function<RandomGenerator, T> generator, Consumer<T> property) {
        if (tries < 1) {
            throw new IllegalArgumentException("tries must be at least 1, was " + tries);
        }
        for (int i = 0; i < tries; i++) {
            long caseSeed = seed + i;
            T input = null;
            try {
                // The generator is inside the try too: a crashing generator still reports its seed.
                input = generator.apply(random(caseSeed));
                property.accept(input);
            } catch (AssertionError | RuntimeException failure) {
                throw new AssertionError(
                        "Property '%s' failed on try %d of %d.%n  input: %s%n  run seed: %d (repeat run: \"-Dprop.seed=%d\")%n  case seed: %d (repeat this input: \"-Dprop.seed=%d\" \"-Dprop.tries=1\")%n  cause: %s"
                                .formatted(
                                        name,
                                        i + 1,
                                        tries,
                                        input == null ? "(generator failed)" : input,
                                        seed,
                                        seed,
                                        caseSeed,
                                        caseSeed,
                                        failure),
                        failure);
            }
        }
    }

    /** The generator used for one input; exposed so tests can rebuild an input from its case seed. */
    public static RandomGenerator random(long seed) {
        return RandomGeneratorFactory.of(ALGORITHM).create(seed);
    }
}
