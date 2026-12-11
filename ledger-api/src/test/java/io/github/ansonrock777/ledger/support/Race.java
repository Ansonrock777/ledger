package io.github.ansonrock777.ledger.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

/**
 * Runs N tasks at the same moment to provoke races (BUILD-PROMPT 9.1 "concurrency testing").
 * One thread per task; every thread waits at a start gate (CountDownLatch), then all are released
 * together, so they really overlap instead of running one after another.
 */
public final class Race {

    /** What one task produced: a value, or the exception it threw. */
    public record Outcome<T>(T value, Throwable error) {

        public boolean ok() {
            return error == null;
        }
    }

    private Race() {}

    public static <T> List<Outcome<T>> run(int tasks, IntFunction<T> task) {
        CountDownLatch ready = new CountDownLatch(tasks);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome<T>>> futures = new ArrayList<>();
        try (ExecutorService pool =
                Executors.newThreadPerTaskExecutor(Thread.ofPlatform().factory())) {
            for (int i = 0; i < tasks; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return new Outcome<>(task.apply(index), null);
                    } catch (Throwable t) {
                        return new Outcome<T>(null, t);
                    }
                }));
            }
            if (!ready.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("tasks did not all start");
            }
            start.countDown(); // release everyone at once
            List<Outcome<T>> outcomes = new ArrayList<>();
            for (Future<Outcome<T>> f : futures) {
                outcomes.add(f.get(120, TimeUnit.SECONDS));
            }
            return outcomes;
        } catch (Exception e) {
            throw new IllegalStateException("race failed to run", e);
        }
    }
}
