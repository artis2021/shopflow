# ADR 0001: Optimistic locking for stock reservation

## Status
Accepted

## Context
ShopFlow must never oversell a product. Many orders can target the same product
at the same time, and each reservation reads the current stock, decrements it,
and writes it back. Two concurrent reservations that both read the same starting
stock could each write a decrement and oversell.

Product rows are read far more often than they are written, and for most
products the write contention on any single row is low. The exception is a brief
spike when a popular item is selling out.

## Decision
Reserve stock with optimistic locking. Each product carries a `@Version` column.
A reservation reads the product, decrements stock in memory, and saves. Hibernate
issues the update with a `WHERE version = ?` clause; if a concurrent transaction
already advanced the version, the update matches zero rows and fails. A bounded,
jittered retry helper then re-runs the whole unit of work against fresh state.

## Consequences
- No reader or non-conflicting writer ever waits on a row lock, so throughput
  stays high in the common low-contention case.
- Every optimistic conflict corresponds to a real committed stock change, so the
  number of retries a thread needs is bounded by the units taken while it races,
  not by wall-clock luck. The retry budget is capped so a pathological hot row
  cannot spin forever.
- Under extreme contention (very high stock with an equally high number of
  simultaneous buyers) some requests could exhaust the retry budget. That is a
  known trade-off; the fallback would be a queue or a single atomic conditional
  update for those specific hot items.

## Alternatives considered
Pessimistic locking (`SELECT ... FOR UPDATE`) would serialize every writer on
the row for the length of the transaction, even when there is no real conflict,
and invites lock-wait timeouts under fan-out load. It trades the common case for
the rare one, which is the wrong bias for a heavy-read catalog.
