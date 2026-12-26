# Double-Entry Ledger Accounting Treatment

ClearLedger follows **accurate bank-perspective double-entry bookkeeping**.

## Fundamental Invariant

Across every posted journal batch and across the entire ledger:

```text
TOTAL DEBITS = TOTAL CREDITS
```

## Account Classification

| Ledger Code | Account Type | Normal Balance | Meaning |
| :--- | :--- | :--- | :--- |
| `1010-CASH-VAULT` | `ASSET` | **Debit** | Simulated bank treasury clearing / cash reserve |
| `2000-{accountNumber}` | `LIABILITY` | **Credit** | Customer deposit liability owed by the bank to the customer |

> **Why are customer bank balances LIABILITIES?** From a bank's accounting perspective, money deposited by a customer belongs to the customer — it is an obligation the bank must repay on demand. Increasing a customer's balance **credits** their liability account; decreasing their balance **debits** their liability account.

## Example Postings

### 1. Opening Deposit of ₹10,000 into Account `CL001000000101`
| Ledger Account | Debit | Credit | Effect |
| :--- | ---: | ---: | :--- |
| `1010-CASH-VAULT` (ASSET) | ₹10,000.00 | ₹0.00 | Bank asset increases |
| `2000-CL001000000101` (LIABILITY) | ₹0.00 | ₹10,000.00 | Balance owed to customer increases |

### 2. Internal Transfer of ₹2,500 from Account A to Account B
| Ledger Account | Debit | Credit | Effect |
| :--- | ---: | ---: | :--- |
| `2000-A` (LIABILITY) | ₹2,500.00 | ₹0.00 | Account A balance decreases by ₹2,500 |
| `2000-B` (LIABILITY) | ₹0.00 | ₹2,500.00 | Account B balance increases by ₹2,500 |

### 3. Reversal of the ₹2,500 Transfer (Immutable Correction)
Original rows are **never updated or deleted**. Instead, a new compensating batch is posted:

| Ledger Account | Debit | Credit | Effect |
| :--- | ---: | ---: | :--- |
| `2000-B` (LIABILITY) | ₹2,500.00 | ₹0.00 | Reverses Account B credit |
| `2000-A` (LIABILITY) | ₹0.00 | ₹2,500.00 | Restores Account A balance |

Running balance for any customer deposit liability account is calculated as:

```text
Balance = SUM(credit_amount) - SUM(debit_amount)
```
