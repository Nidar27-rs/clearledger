package com.clearledger.dto;

import com.clearledger.entity.enums.EventProcessingStatus;
import com.clearledger.entity.enums.OutboxStatus;
import com.clearledger.entity.enums.ReconciliationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class OperationsDtos {
    private OperationsDtos() {}

    public record JournalEntryResponse(
            Long id,
            String journalBatchId,
            Long transactionId,
            String transactionReference,
            Long ledgerAccountId,
            String ledgerCode,
            String ledgerAccountName,
            String ledgerType,
            String accountNumber,
            BigDecimal debitAmount,
            BigDecimal creditAmount,
            String currency,
            String entryType,
            String postingStatus,
            BigDecimal runningBalance,
            String description,
            Long reversalOfEntryId,
            String auditReference,
            Instant postedAt
    ) {}

    public record LedgerSummaryResponse(
            BigDecimal totalDebits,
            BigDecimal totalCredits,
            BigDecimal netImbalance,
            boolean balanced,
            long totalEntries
    ) {}

    public record PaymentEventResponse(
            Long id,
            String eventId,
            String eventType,
            String topic,
            String transactionReference,
            String payload,
            String deliveryChannel,
            EventProcessingStatus processingStatus,
            int retryCount,
            String errorMessage,
            Instant createdAt,
            Instant processedAt
    ) {}

    public record OutboxEventResponse(
            Long id,
            String eventId,
            String eventType,
            String topic,
            String aggregateId,
            OutboxStatus status,
            int retryCount,
            String lastError,
            Instant createdAt,
            Instant publishedAt
    ) {}

    public record EventMonitoringSummaryResponse(
            long totalEvents,
            long processedEvents,
            long retryingEvents,
            long failedEvents,
            long deadLetteredEvents,
            long outboxPending,
            long outboxPublished,
            long outboxDeadLettered,
            String transportMode
    ) {}

    public record ReconciliationAccountDetail(
            Long accountId,
            String accountNumber,
            String accountName,
            BigDecimal storedBalance,
            BigDecimal ledgerCalculatedBalance,
            BigDecimal difference,
            String status
    ) {}

    public record ReconciliationReportResponse(
            Long id,
            String reportReference,
            ReconciliationStatus status,
            int accountsChecked,
            int discrepancyCount,
            int missingEntryCount,
            int duplicateReferenceCount,
            BigDecimal totalDebits,
            BigDecimal totalCredits,
            BigDecimal netLedgerImbalance,
            String summary,
            List<ReconciliationAccountDetail> accountDetails,
            String triggeredBy,
            Instant runAt
    ) {}

    public record AuditLogResponse(
            Long id,
            String actorEmail,
            String actorRole,
            String action,
            String entityType,
            String referenceId,
            String metadata,
            String ipAddress,
            Instant createdAt
    ) {}

    public record DailyVolumePoint(
            String date,
            BigDecimal volume,
            long count,
            long successfulCount,
            long failedCount
    ) {}

    public record AccountSummaryPoint(
            Long accountId,
            String accountNumber,
            String accountName,
            BigDecimal balance,
            BigDecimal totalInflow,
            BigDecimal totalOutflow,
            long transactionCount
    ) {}

    public record AnalyticsOverviewResponse(
            BigDecimal totalPaymentVolume,
            long totalTransactions,
            long successfulTransactions,
            long failedTransactions,
            long pendingTransactions,
            long reversedTransactions,
            long reviewRequiredTransactions,
            String reconciliationStatus,
            Instant lastReconciliationAt,
            BigDecimal totalDebits,
            BigDecimal totalCredits,
            boolean ledgerBalanced,
            long totalAccounts,
            BigDecimal totalBalanceAcrossAccounts,
            List<DailyVolumePoint> dailyVolume,
            List<DailyVolumePoint> weeklyVolume,
            List<DailyVolumePoint> monthlyVolume,
            Map<String, Long> statusDistribution,
            List<PaymentDtos.PaymentResponse> recentPayments,
            List<AccountSummaryPoint> accountSummaries,
            EventMonitoringSummaryResponse eventSummary
    ) {}

    public record SystemSettingsResponse(
            String platformName,
            String currency,
            String databaseMode,
            boolean kafkaEnabled,
            String kafkaPaymentTopic,
            String kafkaReconciliationTopic,
            String kafkaDltTopic,
            BigDecimal reviewThresholdAmount,
            long outboxPollIntervalMs,
            String securityAuthScheme
    ) {}
}
