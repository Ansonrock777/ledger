# ADR-0004: Own seeded property-test helper instead of jqwik
Status: accepted · Date: 2026-12-11 · Task: M0.3

## Context
T7 and the engine tests (edit distance, subset sum, matcher) need property-based tests: check a
rule against hundreds of random inputs, and replay any failure exactly. The usual Java library is
jqwik. Forces: it must run on the JUnit version Spring Boot 4.2 manages (JUnit 6.1), stay small
enough to explain with AI off, and teach what a property test really is.

## Decision
A ~60-line helper, `ledger-api/src/test/java/.../support/PropertyCheck.java`: run a property N
times (default 500), each input from a `L64X128MixRandom` generator seeded with `seed + try`;
on failure print the input, the run seed and the case seed; `-Dprop.seed` and `-Dprop.tries`
replay a run or a single input. It has its own self-test (`PropertyCheckTest`).

## Alternatives rejected
- jqwik 1.10.x: built on JUnit Platform 1.x, its notes say JUnit 6 support may come later "if
  ever", and its release notes ask that 1.10+ not be used by AI coding agents. We respect that.
- Plain loops with `new Random()` in each test: no seed in the failure message, so a red run
  cannot be repeated.

## Consequences
No automatic shrinking (jqwik would reduce a failing input to a minimal one); failures show the
raw random input. Shrinking can be added later (retry with smaller numbers and shorter lists).
The fixed algorithm name avoids `RandomGenerator.getDefault()` changing underneath us. The JDK does not promise the same sequence across JDK versions, so replay a seed on the same JDK major as the failing run (25).
