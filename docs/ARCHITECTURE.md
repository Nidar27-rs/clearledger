# ClearLedger System Architecture

## Architectural Style

ClearLedger is implemented as a **clean modular monolith** using Spring Boot 3 (Java 17) rather than over-fragmented microservices. This preserves strict **ACID transactions** across payments, account balances, double-entry journal postings, idempotency records, and outbox events while cleanly isolating event-driven asynchronous boundaries via Apache Kafka.

## Component Flow

```mermaid
sequenceDiagram
    actor User
    participant FE as React Frontend
    participant PC as PaymentController
    participant PS as PaymentService
    participant DB as PostgreSQL (ACID)
    participant LS as LedgerService
    participant OB as OutboxPublisher
    participant K as Apache Kafka
    participant C as EventConsumer

    User->>FE: Submit Transfer + Idempotency-Key
    FE->>PC: POST /api/payments
    PC->>PS: initiatePayment()
    PS->>DB: Check idempotency_records (UNIQUE)
    PS->>DB: SELECT ... FOR UPDATE (ordered by account ID)
    PS->>PS: Validate status, ownership, balance, BigDecimal
    PS->>LS: postInternalTransfer() (Debit Sender, Credit Receiver)
    LS->>DB: Insert balanced journal_entries
    PS->>DB: Save outbox_events + audit_logs
    DB-->>PS: COMMIT
    PC-->>FE: 201 Created (POSTED)
    OB->>DB: Poll PENDING outbox_events
    OB->>K: Publish event (acks=all, enable.idempotence=true)
    K->>C: Deliver event (at-least-once)
    C->>DB: Deduplicate by event_id -> payment_events
```

## Concurrency & Deadlock Prevention

1. **Ordered Pessimistic Write Locks:** Whenever a transfer locks two accounts `A` and `B`, locks are always acquired in ascending primary-key order: `min(A, B)` then `max(A, B)`. This eliminates circular wait conditions (AB-BA deadlocks) under simultaneous bidirectional transfers.
2. **Optimistic Locking Safety Net:** `@Version` on `Account` provides a secondary guard against stale writes.
3. **Database Balance Constraint:** `CHECK (balance >= 0)` guarantees customer balances can never turn negative even if application code regresses.

## Security Model

- Stateless JWT (`HS256`, JJWT 0.12.6) passed in `Authorization: Bearer <token>`.
- BCrypt password hashing with random per-user salt.
- Method and route-level RBAC (`ROLE_ADMIN` required for reconciliation runs, audit logs, account status changes, and manual event retries).
- Sensitive keys (`password`, `token`, `jwt`, `secret`) are automatically redacted inside `AuditService` before persistence.
