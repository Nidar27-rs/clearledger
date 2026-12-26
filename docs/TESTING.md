# Testing Guide

## Run Automated Tests

```powershell
cd backend
mvn test
```

## Covered Automated Test Scenarios

### `ClearLedgerIntegrationTest` (Spring Boot + MockMvc + H2 PostgreSQL Mode)
1. **Authentication & RBAC:** Verifies unauthenticated 401, invalid credentials 401, customer forbidden 403 on `/api/reconciliation/run` and `/api/audit-logs`, and admin 200 access.
2. **Payment Lifecycle, Double-Entry Balancing, Idempotency & Reversal:**
   - Posts an internal ₹2,500 transfer and verifies exact balance updates.
   - Verifies 2 balanced journal entries and global `SUM(debits) == SUM(credits)`.
   - Replays the identical `Idempotency-Key` and asserts HTTP 200 with `X-Idempotent-Replay: true` and zero duplicate debit.
   - Reuses the same `Idempotency-Key` with a mutated amount and asserts HTTP 409 `IDEMPOTENCY_KEY_MISMATCH`.
   - Reverses the posted transfer and asserts original transaction becomes `REVERSED`, original journal rows remain intact, compensating entries balance, and exact original balances are restored.
3. **Validation & Risk Controls:**
   - Insufficient balance rejected with HTTP 422 and zero balance drift.
   - Self-transfer rejected with HTTP 400.
   - Invalid receiver rejected with HTTP 404.
   - Transfer exceeding ₹5,00,000.00 placed in `REVIEW_REQUIRED` (HTTP 202) without moving funds.
4. **Concurrent Double-Spend Prevention:**
   - Launches 6 parallel transfers of ₹400 each against a shared ₹1,000 balance using `ExecutorService`.
   - Asserts **exactly 2 succeed**, **4 fail**, final balances are ₹200 / ₹800, and the global ledger remains balanced.
5. **Idempotent Consumer & Reconciliation Mismatch Detection:**
   - Delivers the same `eventId` twice to `PaymentEventConsumerService` and verifies only 1 record is persisted.
   - Injects a simulated balance corruption (`+₹123.45`) and verifies `ReconciliationService` returns `FAILED` **without** silently altering the stored balance.

### `KafkaPaymentEventListenerTest` (Mockito)
- Verifies `KafkaPaymentEventListener` consumes a `ConsumerRecord` and delegates processing to the idempotent `PaymentEventConsumerService`.
