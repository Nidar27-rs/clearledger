package com.clearledger.service;

import com.clearledger.dto.OperationsDtos.JournalEntryResponse;
import com.clearledger.dto.OperationsDtos.LedgerSummaryResponse;
import com.clearledger.entity.Account;
import com.clearledger.entity.JournalEntry;
import com.clearledger.entity.LedgerAccount;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.enums.LedgerAccountType;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.JournalEntryRepository;
import com.clearledger.repository.LedgerAccountRepository;
import com.clearledger.security.SecurityUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Core Double-Entry Bookkeeping Engine.
 *
 * Accounting Model (Bank's Perspective):
 * - Customer deposit accounts are LIABILITY accounts (normal balance: CREDIT).
 * - Bank treasury clearing/cash vault is an ASSET account (normal balance: DEBIT).
 * - Opening deposit: DEBIT Treasury Asset (1010-CASH-VAULT), CREDIT Customer Liability (2000-acct).
 * - Internal transfer (A -> B): DEBIT A's Liability (decreases balance), CREDIT B's Liability (increases balance).
 * - Reversal (B -> A): New compensating journal entry DEBIT B's Liability, CREDIT A's Liability.
 *
 * Invariant enforced on EVERY batch: TOTAL DEBITS == TOTAL CREDITS.
 */
@Service
public class LedgerService {

    public static final String TREASURY_LEDGER_CODE = "1010-CASH-VAULT";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final LedgerAccountRepository ledgerAccountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final AccountRepository accountRepository;
    private final SecurityUtils securityUtils;

    public LedgerService(
            LedgerAccountRepository ledgerAccountRepository,
            JournalEntryRepository journalEntryRepository,
            AccountRepository accountRepository,
            SecurityUtils securityUtils) {
        this.ledgerAccountRepository = ledgerAccountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.accountRepository = accountRepository;
        this.securityUtils = securityUtils;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public LedgerAccount ensureTreasuryLedgerAccount() {
        return ledgerAccountRepository.findByLedgerCode(TREASURY_LEDGER_CODE).orElseGet(() -> {
            LedgerAccount treasury = new LedgerAccount();
            treasury.setLedgerCode(TREASURY_LEDGER_CODE);
            treasury.setLedgerName("Simulated Bank Treasury Cash Vault");
            treasury.setLedgerType(LedgerAccountType.ASSET);
            treasury.setCurrency("INR");
            treasury.setSystemAccount(true);
            return ledgerAccountRepository.save(treasury);
        });
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public LedgerAccount createCustomerLedgerAccount(Account account) {
        String code = "2000-" + account.getAccountNumber();
        return ledgerAccountRepository.findByLedgerCode(code).orElseGet(() -> {
            LedgerAccount la = new LedgerAccount();
            la.setAccount(account);
            la.setLedgerCode(code);
            la.setLedgerName("Customer Deposit Liability - " + account.getAccountName());
            la.setLedgerType(LedgerAccountType.LIABILITY);
            la.setCurrency(account.getCurrency());
            la.setSystemAccount(false);
            return ledgerAccountRepository.save(la);
        });
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public List<JournalEntry> postOpeningFunding(Account account, BigDecimal amount, String txReference, Instant postedAt) {
        BigDecimal normalized = normalize(amount);
        if (normalized.compareTo(ZERO) <= 0) {
            return List.of();
        }
        LedgerAccount treasury = ensureTreasuryLedgerAccount();
        LedgerAccount customerLiability = createCustomerLedgerAccount(account);
        String batchId = "JRN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String auditRef = "AUD-" + txReference;

        BigDecimal treasuryRunning = calculateBalanceForLedger(treasury).add(normalized);
        BigDecimal customerRunning = calculateBalanceForLedger(customerLiability).add(normalized);

        JournalEntry debitTreasury = buildEntry(batchId, null, txReference, treasury, "TREASURY-VAULT",
                normalized, ZERO, "OPENING_FUNDING", treasuryRunning,
                "Opening deposit funding vault entry for " + account.getAccountNumber(),
                null, auditRef, postedAt);

        JournalEntry creditCustomer = buildEntry(batchId, null, txReference, customerLiability, account.getAccountNumber(),
                ZERO, normalized, "OPENING_FUNDING", customerRunning,
                "Opening deposit credit to customer liability " + account.getAccountNumber(),
                null, auditRef, postedAt);

        assertBatchBalanced(List.of(debitTreasury, creditCustomer));
        return journalEntryRepository.saveAll(List.of(debitTreasury, creditCustomer));
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public List<JournalEntry> postInternalTransfer(
            Transaction tx,
            Account sourceAccount,
            Account destinationAccount,
            BigDecimal amount,
            String entryType,
            Long reversalOfDebitEntryId,
            Long reversalOfCreditEntryId) {

        BigDecimal normalized = normalize(amount);
        if (normalized.compareTo(ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Journal amount must be positive.");
        }

        LedgerAccount sourceLedger = ledgerAccountRepository.findByAccountId(sourceAccount.getId())
                .orElseGet(() -> createCustomerLedgerAccount(sourceAccount));
        LedgerAccount destLedger = ledgerAccountRepository.findByAccountId(destinationAccount.getId())
                .orElseGet(() -> createCustomerLedgerAccount(destinationAccount));

        String batchId = "JRN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String auditRef = "AUD-" + tx.getTransactionReference();
        Instant postedAt = tx.getPostedAt() != null ? tx.getPostedAt() : Instant.now();

        // Source customer liability is debited (reduces liability owed to sender)
        BigDecimal sourceRunning = sourceAccount.getBalance();
        // Destination customer liability is credited (increases liability owed to receiver)
        BigDecimal destRunning = destinationAccount.getBalance();

        JournalEntry debitLine = buildEntry(
                batchId, tx.getId(), tx.getTransactionReference(), sourceLedger, sourceAccount.getAccountNumber(),
                normalized, ZERO, entryType, sourceRunning,
                tx.getDescription() != null && !tx.getDescription().isBlank()
                        ? tx.getDescription()
                        : ("Debit " + sourceAccount.getAccountNumber() + " -> " + destinationAccount.getAccountNumber()),
                reversalOfDebitEntryId, auditRef, postedAt
        );

        JournalEntry creditLine = buildEntry(
                batchId, tx.getId(), tx.getTransactionReference(), destLedger, destinationAccount.getAccountNumber(),
                ZERO, normalized, entryType, destRunning,
                tx.getDescription() != null && !tx.getDescription().isBlank()
                        ? tx.getDescription()
                        : ("Credit " + destinationAccount.getAccountNumber() + " <- " + sourceAccount.getAccountNumber()),
                reversalOfCreditEntryId, auditRef, postedAt
        );

        List<JournalEntry> batch = List.of(debitLine, creditLine);
        assertBatchBalanced(batch);
        return journalEntryRepository.saveAll(batch);
    }

    public BigDecimal calculateBalanceForLedger(LedgerAccount ledgerAccount) {
        BigDecimal debits = normalize(journalEntryRepository.sumDebitsByLedgerAccount(ledgerAccount.getId()));
        BigDecimal credits = normalize(journalEntryRepository.sumCreditsByLedgerAccount(ledgerAccount.getId()));
        if (ledgerAccount.getLedgerType() == LedgerAccountType.ASSET || ledgerAccount.getLedgerType() == LedgerAccountType.EXPENSE) {
            return debits.subtract(credits).setScale(4, RoundingMode.HALF_UP);
        }
        // Normal balance for LIABILITY / EQUITY / REVENUE is credit
        return credits.subtract(debits).setScale(4, RoundingMode.HALF_UP);
    }

    public void assertBatchBalanced(List<JournalEntry> entries) {
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        for (JournalEntry entry : entries) {
            totalDebit = totalDebit.add(normalize(entry.getDebitAmount()));
            totalCredit = totalCredit.add(normalize(entry.getCreditAmount()));
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            throw new IllegalStateException("Double-entry invariant violated: debits=" + totalDebit + " credits=" + totalCredit);
        }
    }

    @Transactional(readOnly = true)
    public List<JournalEntryResponse> getEntriesByAccount(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        var currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser) && !account.getCustomer().getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not own this account.");
        }
        LedgerAccount ledgerAccount = ledgerAccountRepository.findByAccountId(accountId)
                .orElseGet(() -> createCustomerLedgerAccount(account));
        return journalEntryRepository.findByLedgerAccountIdOrderByPostedAtDescIdDesc(ledgerAccount.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<JournalEntryResponse> getEntriesByTransaction(Long transactionId) {
        List<JournalEntry> entries = journalEntryRepository.findByTransactionIdOrderByIdAsc(transactionId);
        if (entries.isEmpty()) {
            return List.of();
        }
        var currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser)) {
            boolean ownsAny = entries.stream().anyMatch(e ->
                    e.getLedgerAccount().getAccount() != null &&
                    e.getLedgerAccount().getAccount().getCustomer().getUser().getId().equals(currentUser.getId()));
            if (!ownsAny) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have access to this transaction's ledger.");
            }
        }
        return entries.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<JournalEntryResponse> getAllEntries() {
        var currentUser = securityUtils.getCurrentUser();
        List<JournalEntry> all = journalEntryRepository.findAllByOrderByPostedAtDescIdDesc();
        if (securityUtils.isAdmin(currentUser)) {
            return all.stream().map(this::toResponse).toList();
        }
        Long uid = currentUser.getId();
        return all.stream()
                .filter(e -> e.getLedgerAccount().getAccount() != null &&
                        e.getLedgerAccount().getAccount().getCustomer().getUser().getId().equals(uid))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LedgerSummaryResponse getSummary() {
        BigDecimal totalDebits = normalize(journalEntryRepository.sumAllDebits());
        BigDecimal totalCredits = normalize(journalEntryRepository.sumAllCredits());
        BigDecimal netImbalance = totalDebits.subtract(totalCredits).setScale(4, RoundingMode.HALF_UP);
        return new LedgerSummaryResponse(
                totalDebits,
                totalCredits,
                netImbalance,
                netImbalance.compareTo(ZERO) == 0,
                journalEntryRepository.count()
        );
    }

    private JournalEntry buildEntry(String batchId, Long txId, String txRef, LedgerAccount ledgerAccount,
                                    String accountNumber, BigDecimal debit, BigDecimal credit, String entryType,
                                    BigDecimal runningBalance, String description, Long reversalOfEntryId,
                                    String auditRef, Instant postedAt) {
        JournalEntry entry = new JournalEntry();
        entry.setJournalBatchId(batchId);
        entry.setTransactionId(txId);
        entry.setTransactionReference(txRef);
        entry.setLedgerAccount(ledgerAccount);
        entry.setAccountNumber(accountNumber);
        entry.setDebitAmount(debit);
        entry.setCreditAmount(credit);
        entry.setCurrency("INR");
        entry.setEntryType(entryType);
        entry.setPostingStatus("POSTED");
        entry.setRunningBalance(runningBalance);
        entry.setDescription(description);
        entry.setReversalOfEntryId(reversalOfEntryId);
        entry.setAuditReference(auditRef);
        entry.setPostedAt(postedAt);
        return entry;
    }

    private BigDecimal normalize(BigDecimal value) {
        return value == null ? ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    public JournalEntryResponse toResponse(JournalEntry e) {
        return new JournalEntryResponse(
                e.getId(),
                e.getJournalBatchId(),
                e.getTransactionId(),
                e.getTransactionReference(),
                e.getLedgerAccount().getId(),
                e.getLedgerAccount().getLedgerCode(),
                e.getLedgerAccount().getLedgerName(),
                e.getLedgerAccount().getLedgerType().name(),
                e.getAccountNumber(),
                e.getDebitAmount(),
                e.getCreditAmount(),
                e.getCurrency(),
                e.getEntryType(),
                e.getPostingStatus(),
                e.getRunningBalance(),
                e.getDescription(),
                e.getReversalOfEntryId(),
                e.getAuditReference(),
                e.getPostedAt()
        );
    }
}
