# ADR 0003: Transactional outbox for order lifecycle events

## Status
Accepted

## Context
Other parts of a real system (search indexing, email, analytics, fulfillment)
need to know when an order is created, paid, or cancelled. The naive approach is
to publish to a message broker inside the request. That creates a dual-write
problem: the database commit and the broker publish are two separate operations,
so a crash between them either loses an event for a change that happened or
publishes an event for a change that rolled back.

## Decision
Use the transactional outbox pattern. Each order state change writes an
`outbox_events` row in the same database transaction as the state change itself.
Because they share one transaction, the event and the change commit or roll back
together. A scheduled poller reads unpublished rows, publishes them (here it logs
and, in production, would hand them to a broker), and marks them published.

## Consequences
- Events and state changes are always consistent: there is exactly one event per
  committed state change, and none for a change that rolled back.
- Delivery is at-least-once. The poller marks rows only after handling them, so a
  crash mid-batch replays those rows next run. Consumers must be idempotent.
- A small amount of polling latency and one extra table are the cost.

## Alternatives considered
Publishing directly to a broker in the request has the dual-write problem above.
Change-data-capture (for example Debezium reading the WAL) removes the poller but
adds significant operational surface; the outbox is enough for this project and
keeps everything inside the application and its database.
