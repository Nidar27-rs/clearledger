package com.clearledger.service;

import com.clearledger.dto.OperationsDtos.ReconciliationAccountDetail;
import com.clearledger.dto.OperationsDtos.ReconciliationReportResponse;
import com.clearledger.entity.Account;
import com.clearledger.entity.LedgerAccount;
import com.clearledger.entity.ReconciliationReport;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.enums.ReconciliationStatus;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.entity.enums.TransactionType;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.JournalEntryRepository;
import com.clearledger.repository.LedgerAccountRepository;
import com.clearledger.repository.ReconciliationReportRepository;
import com.clearledger.repository.TransactionRepository;
import com.clearledger.security.SecurityUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Automated Ledger Reconciliation Engine.
 * Independently recalculates every account's balance strictly from immutable posted journal_entries,
 * compares against stored accounts.balance, validates global SUM(debits) == SUM(credits),
 * checks missing entries and duplicate transaction references.
 * NEVER silently mutates financial records to make reconciliation pass.
 */
@Service
public class ReconciliationService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final AccountRepository accountRepository;
    private final LedgerAccountRepository ledgerAccountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final TransactionRepository transactionRepository;
    private final ReconciliationReportRepository reportRepository;
    private final LedgerService ledgerService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    public ReconciliationService(
            AccountRepository accountRepository,
            LedgerAccountRepository ledgerAccountRepository,
            JournalEntryRepository journalEntryRepository,
            TransactionRepository transactionRepository,
            ReconciliationReportRepository reportRepository,
            LedgerService ledgerService,
            OutboxService outboxService,
            AuditService auditService,
            SecurityUtils securityUtils,
            ObjectMapper objectMapper) {
        this.accountRepository = accountRepository;
        this.ledgerAccountRepository = ledgerAccountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.transactionRepository = transactionRepository;
        this.reportRepository = reportRepository;
        this.ledgerService = ledgerService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.securityUtils = securityUtils;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReconciliationReportResponse runReconciliation(String triggeredByOverride) {
        String triggeredBy = triggeredByOverride != null ? triggeredByOverride : securityUtils.getCurrentActorEmailOrSystem();
        String reportRef = "REC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();

        List<Account> accounts = accountRepository.findAllByOrderByCreatedAtDesc();
        List<ReconciliationAccountDetail> details = new ArrayList<>();
        int discrepancyCount = 0;

        for (Account account : accounts) {
            LedgerAccount la = ledgerAccountRepository.findByAccountId(account.getId()).orElse(null);
            BigDecimal ledgerCalculated = la == null ? ZERO : ledgerService.calculateBalanceForLedger(la);
            BigDecimal stored = account.getBalance().setScale(4, RoundingMode.HALF_UP);
            BigDecimal diff = stored.subtract(ledgerCalculated).setScale(4, RoundingMode.HALF_UP);
            boolean matched = diff.compareTo(ZERO) == 0;
            if (!matched) {
                discrepancyCount++;
            }
            details.add(new ReconciliationAccountDetail(
                    account.getId(),
                    account.getAccountNumber(),
                    account.getAccountName(),
                    stored,
                    ledgerCalculated,
                    diff,
                    matched ? "MATCHED" : "MISMATCH"
            ));
        }

        // Check global double-entry invariant
        BigDecimal totalDebits = normalize(journalEntryRepository.sumAllDebits());
        BigDecimal totalCredits = normalize(journalEntryRepository.sumAllCredits());
        BigDecimal netImbalance = totalDebits.subtract(totalCredits).setScale(4, RoundingMode.HALF_UP);

        // Check missing journal entries for POSTED/REVERSED transfers
        List<Transaction> postedTxs = transactionRepository.findByStatusIn(
                List.of(TransactionStatus.POSTED, TransactionStatus.REVERSED));
        int missingEntryCount = 0;
        for (Transaction tx : postedTxs) {
            if (tx.getTransactionType() != TransactionType.OPENING_FUNDING &&
                    !journalEntryRepository.existsByTransactionId(tx.getId())) {
                missingEntryCount++;
            }
        }

        // Check duplicate transaction references
        int duplicateRefCount = transactionRepository.findDuplicateReferences().size();

        // Check pending review items (informational warning if no hard failures)
        long reviewRequiredCount = transactionRepository.countByStatus(TransactionStatus.REVIEW_REQUIRED);

        ReconciliationStatus status;
        String summary;
        if (discrepancyCount > 0 || netImbalance.compareTo(ZERO) != 0 || missingEntryCount > 0 || duplicateRefCount > 0) {
            status = ReconciliationStatus.FAILED;
            summary = String.format("Reconciliation FAILED: %d balance mismatches, %d missing entries, %d duplicate refs, net imbalance INR %s.",
                    discrepancyCount, missingEntryCount, duplicateRefCount, netImbalance.setScale(2, RoundingMode.HALF_UP));
        } else if (reviewRequiredCount > 0) {
            status = ReconciliationStatus.WARNING;
            summary = String.format("All %d accounts matched ledger entries (debits = credits). %d high-value transaction(s) await manual review.",
                    accounts.size(), reviewRequiredCount);
        } else {
            status = ReconciliationStatus.PASS;
            summary = String.format("Reconciliation PASSED: All %d accounts match immutable ledger entries with zero imbalance.", accounts.size());
        }

        ReconciliationReport report = new ReconciliationReport();
        report.setReportReference(reportRef);
        report.setStatus(status);
        report.setAccountsChecked(accounts.size());
        report.setDiscrepancyCount(discrepancyCount);
        report.setMissingEntryCount(missingEntryCount);
        report.setDuplicateReferenceCount(duplicateRefCount);
        report.setTotalDebits(totalDebits);
        report.setTotalCredits(totalCredits);
        report.setNetLedgerImbalance(netImbalance);
        report.setSummary(summary);
        report.setDetailsJson(serializeDetails(details));
        report.setTriggeredBy(triggeredBy);
        report.setRunAt(Instant.now());
        report = reportRepository.save(report);

        outboxService.enqueueReconciliationEvent(reportRef, Map.of(
                "reportReference", reportRef,
                "status", status.name(),
                "accountsChecked", accounts.size(),
                "discrepancyCount", discrepancyCount,
                "totalDebits", totalDebits.toPlainString(),
                "totalCredits", totalCredits.toPlainString()
        ));

        auditService.logAs(triggeredBy, securityUtils.getCurrentActorRoleOrSystem(),
                "RECONCILIATION_RUN", "RECONCILIATION_REPORT", reportRef,
                Map.of(
                        "status", status.name(),
                        "accountsChecked", accounts.size(),
                        "discrepancyCount", discrepancyCount,
                        "netImbalance", netImbalance.toPlainString()
                ), null);

        return toResponse(report);
    }

    @Transactional(readOnly = true)
    public List<ReconciliationReportResponse> getReports() {
        return reportRepository.findAllByOrderByRunAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReconciliationReportResponse getLatestReport() {
        return reportRepository.findTopByOrderByRunAtDesc()
                .map(this::toResponse)
                .orElse(null);
    }

    private BigDecimal normalize(BigDecimal val) {
        return val == null ? ZERO : val.setScale(4, RoundingMode.HALF_UP);
    }

    private String serializeDetails(List<ReconciliationAccountDetail> details) {
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private List<ReconciliationAccountDetail> deserializeDetails(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    public ReconciliationReportResponse toResponse(ReconciliationReport r) {
        return new ReconciliationReportResponse(
                r.getId(),
                r.getReportReference(),
                r.getStatus(),
                r.getAccountsChecked(),
                r.getDiscrepancyCount(),
                r.getMissingEntryCount(),
                r.getDuplicateReferenceCount(),
                r.getTotalDebits(),
                r.getTotalCredits(),
                r.getNetLedgerImbalance(),
                r.getSummary(),
                deserializeDetails(r.getDetailsJson()),
                r.getTriggeredBy(),
                r.getRunAt()
        );
    }
}
