# REST API Documentation

Interactive OpenAPI / Swagger UI is available when the backend is running:
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **OpenAPI JSON:** http://localhost:8080/v3/api-docs

All protected endpoints require: `Authorization: Bearer <JWT>`.

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a new `ROLE_CUSTOMER` user |
| `POST` | `/api/auth/login` | Public | Authenticate and receive JWT token |
| `GET` | `/api/auth/me` | Auth | Current user profile |
| `POST` | `/api/accounts` | Auth | Create simulated INR account (optional opening deposit) |
| `GET` | `/api/accounts` | Auth | List owned accounts (or all for Admin) |
| `GET` | `/api/accounts/directory` | Auth | Active recipient directory (no balances exposed) |
| `GET` | `/api/accounts/{id}` | Auth | Account details (ownership enforced) |
| `GET` | `/api/accounts/{id}/balance` | Auth | Available INR balance |
| `GET` | `/api/accounts/{id}/transactions` | Auth | Account transaction history |
| `PATCH` | `/api/accounts/{id}/status` | Admin | Freeze / Activate / Close account |
| `POST` | `/api/payments` | Auth | Initiate transfer (supports `Idempotency-Key` header) |
| `GET` | `/api/payments` | Auth | Filter payments (`status`, `accountId`, `reference`, `from`, `to`) |
| `GET` | `/api/payments/{id}` | Auth | Get payment by ID |
| `POST` | `/api/payments/{id}/reverse` | Auth/Admin | Reverse a `POSTED` payment via compensating entries |
| `GET` | `/api/ledger/summary` | Auth | Global total debits, credits, balance invariant |
| `GET` | `/api/ledger/entries` | Auth | Immutable journal entries |
| `GET` | `/api/ledger/{accountId}` | Auth | Account ledger entries |
| `GET` | `/api/ledger/transactions/{transactionId}` | Auth | Balanced journal pair for transaction |
| `POST` | `/api/reconciliation/run` | Admin | Execute automated reconciliation |
| `GET` | `/api/reconciliation/reports` | Admin | List reconciliation report history |
| `GET` | `/api/events` | Auth | Filter domain events (`status`, `eventType`, `reference`) |
| `GET` | `/api/events/summary` | Auth | Event & outbox pipeline counters |
| `GET` | `/api/events/outbox` | Auth | Outbox event queue records |
| `GET` | `/api/events/{id}` | Auth | Get single event payload |
| `POST` | `/api/events/{id}/retry` | Admin | Retry failed/DLT event |
| `GET` | `/api/audit-logs` | Admin | Filter immutable audit trail (`action`, `actor`, `referenceId`) |
| `GET` | `/api/analytics/overview` | Auth | Dashboard KPIs, volume buckets, status distribution |
| `GET` | `/api/settings` | Auth | Non-sensitive platform runtime configuration |
