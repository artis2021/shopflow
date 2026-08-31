# ADR 0004: Saga with compensation instead of a distributed transaction

## Status
Accepted

## Context
Checkout spans several steps that each change different data: reserve stock,
record a payment, and confirm the order. These could involve different aggregates
and, in a larger system, different services or an external payment processor. If
a later step fails, the earlier committed steps must be undone so the system does
not leak reserved stock or leave an order half-paid.

## Decision
Model checkout as a local orchestrated saga. A small orchestrator runs the steps
in order and pushes a compensating action onto a stack after each step commits.
If any step fails, the orchestrator runs the compensations in reverse order to
unwind the committed work, then rethrows. The steps are: reserve stock (compensate
by cancelling the order and restoring stock), record payment (compensate by
voiding the payment), and confirm the order.

## Consequences
- Each step commits its own local ACID transaction, so no long-lived locks span
  the whole checkout.
- The system reaches consistency through compensation rather than atomicity. There
  is a brief window where a reservation exists without a confirmed order; a failure
  then triggers the compensation that releases it.
- Compensations must be safe to run and, ideally, idempotent, since a compensation
  can itself be retried.

## Alternatives considered
A distributed transaction (two-phase commit across the resources) would give
atomicity but needs a coordinator and holds locks across all participants until
the global commit, which blocks and scales poorly. It also does not extend to an
external payment processor that offers no XA support. The saga fits an operation
that crosses aggregate and service boundaries.
