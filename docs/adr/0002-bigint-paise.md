# ADR-0002: Money as BIGINT paise, not NUMERIC or floating point
Status: accepted · Date: 2026-12-11 · Task: M1.1

## Context
Every amount in the ledger must add up exactly: the zero-sum trigger compares a SUM with 0, and
the integrity check compares cached balances with sums of entries. One currency only (INR), whose
smallest unit is the paisa (1 rupee = 100 paise). Forces: exactness, speed, simple code, the
same type in Java, SQL and JSON.

## Decision
Store and pass every amount as a whole number of paise: `BIGINT` in Postgres, `long` in Java,
an integer `amountPaise` in JSON. Rupees appear only at the edge (the UI formats paise with
`Intl.NumberFormat('en-IN')`).

## Alternatives rejected
- `double`/`float`: binary fractions cannot hold 0.1 exactly; `0.1 + 0.2 = 0.30000000000000004`
  (PaiseNotDoubleTest). Errors add up over many entries and break SUM = 0.
- `NUMERIC(19,2)` + `BigDecimal`: exact, but slower, easy to misuse (`new BigDecimal(0.1)`,
  `equals` vs `compareTo`, scale rules), and invites fractional paise, which INR never needs.
- Storing rupees as integers: cannot hold 50 paise.

## Consequences
- Every amount is an integer, so equality and sums are exact and cheap.
- A `long` holds about 9.2 x 10^16 rupees: overflow is not a practical risk; Java code that adds
  amounts uses `Math.addExact` where a sum could grow without bound.
- Multi-currency would need a currency column and minor units per currency (out of scope).
- Division (interest, fees, splitting) would need an explicit rounding rule; none exists here.
