# Database Design

ClearLedger uses Flyway migration `V1__init_schema.sql` written in strict PostgreSQL-compatible SQL (verified on H2 `MODE=PostgreSQL` and ready for PostgreSQL 16). All monetary columns use `NUMERIC(19, 4)`.

## Entity-Relationship Diagram

```mermaid
erDiagram
    users ||--o| customers : "has profile"
    customers ||--o{ accounts : "owns"
    accounts ||--o| ledger_accounts : "maps to"
    accounts ||--o{ transactions : "source / destination"
    transactions ||--o{ journal_entries : "posts balanced pair"
    ledger_accounts ||--o{ journal_entries : "tracks postings"
    transactions ||--o{ idempotency_records : "deduplicates"
    users ||--o{ idempotency_records : "initiates"
```

## Core Tables (11)

| Table | Purpose | Key Constraints |
| :--- | :--- | :--- |
| `users` | Auth identity, BCrypt hash, RBAC role | `UNIQUE(email)`, `CHECK(role IN ('ROLE_ADMIN','ROLE_CUSTOMER'))` |
| `customers` | Banking profile & KYC status | `UNIQUE(user_id)`, `UNIQUE(customer_code)` |
| `accounts` | Simulated INR deposit accounts | `UNIQUE(account_number)`, `CHECK(balance >= 0)`, `version` |
| `ledger_accounts` | Double-entry Chart of Accounts | `UNIQUE(ledger_code)`, `CHECK(ledger_type IN (...))` |
| `transactions` | Payment & reversal records | `UNIQUE(transaction_reference)`, `CHECK(amount > 0)`, `CHECK(source <> dest)` |
| `journal_entries` | Immutable ledger lines | `CHECK(single-sided debit XOR credit)`, `CHECK(posting_status = 'POSTED')` |
| `idempotency_records` | Duplicate request guard | `UNIQUE(idempotency_key)`, SHA-256 `request_hash` |
| `outbox_events` | Transactional outbox queue | `UNIQUE(event_id)`, retry counters & backoff timestamp |
| `payment_events` | Idempotent consumer tracking | `UNIQUE(event_id)`, delivery channel & status |
| `reconciliation_reports` | Historical verification runs | `UNIQUE(report_reference)`, `PASS`/`WARNING`/`FAILED` |
| `audit_logs` | Immutable security/ops trail | Indexed by action, actor, reference, created_at |
