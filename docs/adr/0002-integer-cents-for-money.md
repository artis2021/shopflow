# ADR 0002: Store money as integer cents

## Status
Accepted

## Context
Prices, order totals, and payment amounts must be exact. Binary floating-point
types (`float`, `double`) cannot represent most decimal fractions exactly, so
they drift under addition and multiplication. A cent lost to rounding in a
checkout system is a correctness bug and an accounting problem.

## Decision
Represent every monetary value as an integer number of cents, stored in `BIGINT`
columns and carried as `long` in Java. A price of 1299.00 units is stored as
`129900`. All arithmetic (line totals, order totals) uses integer operations,
which are exact.

## Consequences
- Money math is exact and reproducible; no rounding mode to reason about for
  simple sums.
- The domain never exposes a `double` or `BigDecimal` for stored money. Formatting
  to a decimal string for display is a presentation concern handled at the edge.
- `long` cents comfortably covers realistic amounts (over ninety quadrillion
  cents), so overflow is not a practical concern for this domain.

## Alternatives considered
`BigDecimal` is also exact and would suit multi-currency math with fractional
minor units. It is heavier to store and compare and easier to misuse (scale and
rounding mistakes). For a single-currency checkout, integer cents are simpler and
harder to get wrong.
