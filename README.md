# CLEARLEDGER

**Event-Driven Banking Payment & Double-Entry Ledger Platform** *(Educational Simulation)*

ClearLedger is an enterprise-style simulated banking core built to demonstrate how reliable financial transaction systems guarantee correctness, consistency, auditability, and fault tolerance.

> **Educational Simulation Disclaimer:** ClearLedger uses **simulated INR funds and fictional demo profiles only**. It does **not** connect to real banking accounts, payment gateways, real personal information, or live financial networks.

---

## Key Features

- **Authentication & RBAC:** Customer registration, login, BCrypt password hashing, stateless JWT authentication, and `ROLE_ADMIN` / `ROLE_CUSTOMER` enforcement.
- **Simulated INR Bank Accounts:** Unique account number generation (`CL00xxxxxxxxxx`), ownership validation, balance tracking, freeze/activate controls, and automatic liability ledger linking.
- **ACID Payment Processing Engine:** Internal account-to-account transfers using `BigDecimal` (scale 4, `HALF_UP`), positive/self-transfer/status/balance validation, deadlock-free ordered pessimistic write locks, and automatic `REVIEW_REQUIRED` flagging above ₹5,00,000.00.
- **Idempotency Guarantees:** `Idempotency-Key` HTTP header backed by a database `UNIQUE` constraint and SHA-256 request payload fingerprinting.
- **Immutable Double-Entry Financial Ledger:** Every transfer debits the sender's customer deposit liability and credits the receiver's customer deposit liability (`TOTAL DEBITS = TOTAL CREDITS`). Reversals create compensating journal entries — posted rows are never deleted.
- **Event-Driven Architecture (Kafka + Transactional Outbox):** Atomic outbox event capture inside the payment database transaction, scheduled publisher with bounded exponential retry, Dead-Letter Topic (`clearledger.payment.events.dlt`), and idempotent consumer deduplication by `event_id`.
- **Automated Reconciliation Engine:** Independently recalculates every account balance from posted `journal_entries`, checks the global debit/credit invariant, detects missing entries and duplicate references, and emits `PASS` / `WARNING` / `FAILED` reports without silently modifying balances.
- **Immutable Audit Trail:** Sanitized logs for login, registration, account creation, payment lifecycle, reversals, and reconciliation runs (sensitive fields redacted).
- **Enterprise Fintech Dashboard:** 10-module responsive banking UI with live Recharts visualizations, transaction inspection drawer, reversal workflow, event payload inspector, and CSV exports.

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend** | Java 17, Spring Boot 3.4.3, Spring Security, Spring Data JPA, Hibernate, Bean Validation, JJWT 0.12.6, Springdoc OpenAPI (Swagger UI) |
| **Database & Migrations** | PostgreSQL 16, Flyway (`V1__init_schema.sql`), H2 (`MODE=PostgreSQL`) for standalone local development/testing |
| **Messaging** | Apache Kafka 3.9.0 (KRaft mode), Spring Kafka, Transactional Outbox Pattern, In-Process Outbox fallback for local mode |
| **Frontend** | React 18, TypeScript, Vite 6, Tailwind CSS 3, Recharts, Lucide React, React Router 6 |
| **Testing** | JUnit 5, Spring Boot Test (`MockMvc`), Mockito |
| **Tooling & Deployment** | Maven, Docker, Docker Compose, Nginx, Python 3 stdlib verification CLI (`scripts/verify_ledger.py`) |

---

## Architecture

```mermaid
flowchart LR
    UI["React + TypeScript Frontend<br/>(Vite / Tailwind / Recharts)"] -->|JWT REST API| API["Spring Boot 3 Backend<br/>(Security + JPA + Validation)"]
    API -->|ACID Tx + Pessimistic Lock| DB[("PostgreSQL 16<br/>(Flyway Migrations)")]
    API -->|Same ACID Tx| OB["outbox_events Table"]
    OB -->|Scheduled Poller + Retry| PUB["OutboxPublisherService"]
    PUB -->|kafka.enabled=true| KAFKA["Apache Kafka (KRaft)<br/>payment / reconciliation / DLT"]
    PUB -->|kafka.enabled=false| LOCAL["In-Process Dispatcher<br/>(Local Standalone Mode)"]
    KAFKA --> CONS["PaymentEventConsumerService<br/>(Idempotent by event_id)"]
    LOCAL --> CONS
    CONS --> DB
    API -->|Admin Trigger| REC["Reconciliation Engine"]
    REC --> DB
```

---

## Setup Instructions (Windows PowerShell)

### Option 1: Docker Compose (Recommended — Full PostgreSQL 16 + Apache Kafka)

```powershell
cd clearledger
Copy-Item .env.example .env
# Edit .env and replace all placeholder secrets (JWT_SECRET, DB_PASSWORD, etc.)
docker compose up --build
```

Services started:
- **Frontend UI:** http://localhost:5173
- **Backend API:** http://localhost:8080
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **PostgreSQL 16:** `localhost:5432`
- **Apache Kafka:** `localhost:9092`

### Option 2: Local Standalone Mode (No Docker Required)

Uses Flyway with the exact same PostgreSQL-compatible SQL schema running on H2 (`MODE=PostgreSQL`) and an in-process transactional outbox dispatcher fallback.

**Terminal 1 — Backend:**
```powershell
cd clearledger/backend
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

**Terminal 2 — Frontend:**
```powershell
cd clearledger/frontend
npm install
npm run dev
```

---

## Local Demo Credentials *(Educational Simulation Only)*

> These accounts are **fictional, seeded strictly for local simulation** when `DEMO_SEED_ENABLED=true`. Disable demo seeding and rotate all secrets before any shared or non-local deployment.

| Role | Email | Password | Permissions |
| :--- | :--- | :--- | :--- |
| **Administrator** | `admin@clearledger.bank` | `Admin@2026!` | Full access: all accounts, payments, ledger, reconciliation, audit logs, event retries |
| **Customer** | `aarav.mehta@example.com` | `Customer@2026!` | Own accounts, initiate transfers, view own transactions/ledger |
| **Customer** | `priya.nair@example.com` | `Customer@2026!` | Own accounts, initiate transfers, view own transactions/ledger |
| **Customer** | `vikram.rao@example.com` | `Customer@2026!` | Corporate & payroll reserve accounts, initiate transfers |

---

## Screenshots

> Add captured screenshots to `docs/screenshots/` and link them here before publishing:

| View | Preview |
| :--- | :--- |
| Executive Banking Dashboard | *`docs/screenshots/dashboard.png` (add screenshot)* |
| Payment Engine & Idempotency Replay | *`docs/screenshots/payments.png` (add screenshot)* |
| Double-Entry Financial Ledger | *`docs/screenshots/ledger.png` (add screenshot)* |
| Automated Reconciliation Report | *`docs/screenshots/reconciliation.png` (add screenshot)* |
| Kafka & Outbox Event Monitoring | *`docs/screenshots/events.png` (add screenshot)* |

---

## Running Automated Tests

```powershell
cd clearledger/backend
mvn test
```

See [docs/TESTING.md](docs/TESTING.md) for full test coverage details.

## Optional Python Verification Script

```powershell
cd clearledger
python scripts/verify_ledger.py
```

---

## Documentation

- [System Architecture](docs/ARCHITECTURE.md)
- [Database Design](docs/DATABASE_DESIGN.md)
- [Double-Entry Ledger Accounting](docs/LEDGER_ACCOUNTING.md)
- [Kafka Events & Transactional Outbox](docs/KAFKA_EVENTS.md)
- [REST API Documentation](docs/API_DOCUMENTATION.md)
- [Testing Guide](docs/TESTING.md)

## Known Limitations & Future Improvements

- Local standalone mode runs H2 in PostgreSQL compatibility mode with an in-process outbox dispatcher when Docker is not running. Start Docker Compose to use live PostgreSQL 16 and Apache Kafka.
- Restrict `/api/events/**` and `/api/ledger/summary` to `ROLE_ADMIN` (or scope per customer) before any multi-tenant deployment.
- Persist failed payment attempts in `idempotency_records` so replayed failed `Idempotency-Key` requests return the original rejection deterministically.
- Add maker-checker approval endpoints and UI for `REVIEW_REQUIRED` high-value transfers.
- Add frontend unit/E2E tests (Vitest / Playwright) and Testcontainers CI tests for PostgreSQL + Kafka.
