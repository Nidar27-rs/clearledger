package com.clearledger.entity;

import com.clearledger.entity.enums.ReconciliationStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "reconciliation_reports")
public class ReconciliationReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_reference", nullable = false, unique = true, length = 64)
    private String reportReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReconciliationStatus status;

    @Column(name = "accounts_checked", nullable = false)
    private int accountsChecked;

    @Column(name = "discrepancy_count", nullable = false)
    private int discrepancyCount;

    @Column(name = "missing_entry_count", nullable = false)
    private int missingEntryCount;

    @Column(name = "duplicate_reference_count", nullable = false)
    private int duplicateReferenceCount;

    @Column(name = "total_debits", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalDebits;

    @Column(name = "total_credits", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalCredits;

    @Column(name = "net_ledger_imbalance", nullable = false, precision = 19, scale = 4)
    private BigDecimal netLedgerImbalance;

    @Column(nullable = false, length = 1000)
    private String summary;

    @Column(name = "details_json", columnDefinition = "TEXT")
    private String detailsJson;

    @Column(name = "triggered_by", nullable = false, length = 150)
    private String triggeredBy;

    @Column(name = "run_at", nullable = false)
    private Instant runAt;

    @PrePersist
    public void prePersist() {
        if (this.runAt == null) this.runAt = Instant.now();
        this.totalDebits = this.totalDebits.setScale(4, RoundingMode.HALF_UP);
        this.totalCredits = this.totalCredits.setScale(4, RoundingMode.HALF_UP);
        this.netLedgerImbalance = this.netLedgerImbalance.setScale(4, RoundingMode.HALF_UP);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReportReference() { return reportReference; }
    public void setReportReference(String reportReference) { this.reportReference = reportReference; }
    public ReconciliationStatus getStatus() { return status; }
    public void setStatus(ReconciliationStatus status) { this.status = status; }
    public int getAccountsChecked() { return accountsChecked; }
    public void setAccountsChecked(int accountsChecked) { this.accountsChecked = accountsChecked; }
    public int getDiscrepancyCount() { return discrepancyCount; }
    public void setDiscrepancyCount(int discrepancyCount) { this.discrepancyCount = discrepancyCount; }
    public int getMissingEntryCount() { return missingEntryCount; }
    public void setMissingEntryCount(int missingEntryCount) { this.missingEntryCount = missingEntryCount; }
    public int getDuplicateReferenceCount() { return duplicateReferenceCount; }
    public void setDuplicateReferenceCount(int duplicateReferenceCount) { this.duplicateReferenceCount = duplicateReferenceCount; }
    public BigDecimal getTotalDebits() { return totalDebits; }
    public void setTotalDebits(BigDecimal totalDebits) { this.totalDebits = totalDebits.setScale(4, RoundingMode.HALF_UP); }
    public BigDecimal getTotalCredits() { return totalCredits; }
    public void setTotalCredits(BigDecimal totalCredits) { this.totalCredits = totalCredits.setScale(4, RoundingMode.HALF_UP); }
    public BigDecimal getNetLedgerImbalance() { return netLedgerImbalance; }
    public void setNetLedgerImbalance(BigDecimal netLedgerImbalance) { this.netLedgerImbalance = netLedgerImbalance.setScale(4, RoundingMode.HALF_UP); }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getDetailsJson() { return detailsJson; }
    public void setDetailsJson(String detailsJson) { this.detailsJson = detailsJson; }
    public String getTriggeredBy() { return triggeredBy; }
    public void setTriggeredBy(String triggeredBy) { this.triggeredBy = triggeredBy; }
    public Instant getRunAt() { return runAt; }
    public void setRunAt(Instant runAt) { this.runAt = runAt; }
}
