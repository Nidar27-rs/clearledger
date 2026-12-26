# Kafka Events & Transactional Outbox Pattern

## Why Transactional Outbox?

Publishing directly to Kafka inside a database transaction creates the **dual-write problem**:
- If the database commits and Kafka fails, downstream systems miss the event.
- If Kafka succeeds and the database rolls back, downstream systems process a ghost payment.

ClearLedger solves this using the **Transactional Outbox Pattern**:
1. Inside the exact same ACID transaction as the payment and journal entries, `OutboxService` inserts a row into `outbox_events` with status `PENDING`.
2. After commit, `OutboxPublisherService` reads ready rows and sends them to Apache Kafka (with `acks=all` and `enable.idempotence=true`), updating status to `PUBLISHED`.
3. Failures schedule bounded exponential backoff retries (`RETRY_SCHEDULED`). After `max_retries` (default `5`), the event moves to the **Dead-Letter Topic** (`clearledger.payment.events.dlt`) and is marked `DEAD_LETTERED`.

## Topics

- `clearledger.payment.events` (3 partitions, keyed by `transactionReference` to preserve per-transaction ordering)
- `clearledger.reconciliation.events` (1 partition)
- `clearledger.payment.events.dlt` (Dead-Letter Topic)

## Domain Events

- `PaymentInitiated`
- `PaymentValidated`
- `PaymentPosted`
- `PaymentFailed`
- `PaymentReversed`
- `ReconciliationCompleted`

## Application-Level Idempotent Consumption

Kafka does **not** magically provide exactly-once business processing across external side effects by itself. Consumers must be **idempotent**:
- Every event carries a globally unique `eventId` (`EVT-...`).
- `payment_events` enforces a database `UNIQUE` constraint on `event_id`.
- `PaymentEventConsumerService` checks whether `eventId` is already `PROCESSED`; duplicate deliveries are safely skipped without repeating side effects.

## Local Standalone Fallback

When `clearledger.kafka.enabled=false` (default in the `local` profile when Docker isn't running), `OutboxPublisherService` routes outbox payloads directly to `PaymentEventConsumerService` via the in-process dispatcher while preserving full outbox tracking, retry counts, and Event Monitoring UI visibility.
