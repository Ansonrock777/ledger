# Randomised testing with seeds

_Draft by Claude, to be rewritten by Anson._

Property tests check a rule on hundreds of random inputs. Seeding the generator makes every input reproducible, so a failure can be replayed exactly with -Dprop.seed.

- Where in this repo: `support/PropertyCheck`
- Proved by: PropertyCheckTest, T7, engine properties
