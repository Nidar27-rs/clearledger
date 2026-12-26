package com.clearledger.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Immutable double-entry ledger line.
 * Posted entries must never be updated or deleted; corrections are recorded via compensating reversal entries.
 */
@Entity
@Table(name = "journal_entries")
public class JournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "journal_batch_id", nullable = false, length = 64)
    private String journalBatchId;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "transaction_reference", nullable = false, length = 64)
    private String transactionReference;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "ledger_account_id", nullable = false)
    private LedgerAccount ledgerAccount;

    @Column(name = "account_number", nullable = false, length = 32)
    private String accountNumber;

    @Column(name = "debit_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal debitAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(name = "credit_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal creditAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "entry_type", nullable = false, length = 30)
    private String entryType = "TRANSFER";

    @Column(name = "posting_status", nullable = false, length = 20)
    private String postingStatus = "POSTED";

    @Column(name = "running_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal runningBalance;

    @Column(length = 255)
    private String description;

    @Column(name = "reversal_of_entry_id")
    private Long reversalOfEntryId;

    @Column(name = "audit_reference", nullable = false, length = 64)
    private String auditReference;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    @PrePersist
    public void prePersist() {
        if (this.postedAt == null) this.postedAt = Instant.now();
        this.debitAmount = this.debitAmount.setScale(4, RoundingMode.HALF_UP);
        this.creditAmount = this.creditAmount.setScale(4, RoundingMode.HALF_UP);
        if (this.runningBalance != null) {
            this.runningBalance = this.runningBalance.setScale(4, RoundingMode.HALF_UP);
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getJournalBatchId() { return journalBatchId; }
    public void setJournalBatchId(String journalBatchId) { this.journalBatchId = journalBatchId; }
    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }
    public String getTransactionReference() { return transactionReference; }
    public void setTransactionReference(String transactionReference) { this.transactionReference = transactionReference; }
    public LedgerAccount getLedgerAccount() { return ledgerAccount; }
    public void setLedgerAccount(LedgerAccount ledgerAccount) { this.ledgerAccount = ledgerAccount; }
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public BigDecimal getDebitAmount() { return debitAmount; }
    public void setDebitAmount(BigDecimal debitAmount) { this.debitAmount = debitAmount.setScale(4, RoundingMode.HALF_UP); }
    public BigDecimal getCreditAmount() { return creditAmount; }
    public void setCreditAmount(BigDecimal creditAmount) { this.creditAmount = creditAmount.setScale(4, RoundingMode.HALF_UP); }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getEntryType() { return entryType; }
    public void setEntryType(String entryType) { this.entryType = entryType; }
    public String getPostingStatus() { return postingStatus; }
    public void setPostingStatus(String postingStatus) { this.postingStatus = postingStatus; }
    public BigDecimal getRunningBalance() { return runningBalance; }
    public void setRunningBalance(BigDecimal runningBalance) { this.runningBalance = runningBalance.setScale(4, RoundingMode.HALF_UP); }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Long getReversalOfEntryId() { return reversalOfEntryId; }
    public void setReversalOfEntryId(Long reversalOfEntryId) { this.reversalOfEntryId = reversalOfEntryId; }
    public String getAuditReference() { return auditReference; }
    public void setAuditReference(String auditReference) { this.auditReference = auditReference; }
    public Instant getPostedAt() { return postedAt; }
    public void setPostedAt(Instant postedAt) { this.postedAt = postedAt; }
}
