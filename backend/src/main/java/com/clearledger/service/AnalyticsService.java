package com.clearledger.service;

import com.clearledger.dto.OperationsDtos.AccountSummaryPoint;
import com.clearledger.dto.OperationsDtos.AnalyticsOverviewResponse;
import com.clearledger.dto.OperationsDtos.DailyVolumePoint;
import com.clearledger.dto.OperationsDtos.EventMonitoringSummaryResponse;
import com.clearledger.dto.OperationsDtos.LedgerSummaryResponse;
import com.clearledger.dto.PaymentDtos.PaymentResponse;
import com.clearledger.entity.Account;
import com.clearledger.entity.Customer;
import com.clearledger.entity.ReconciliationReport;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.EventProcessingStatus;
import com.clearledger.entity.enums.OutboxStatus;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.OutboxEventRepository;
import com.clearledger.repository.PaymentEventRepository;
import com.clearledger.repository.ReconciliationReportRepository;
import com.clearledger.repository.TransactionRepository;
import com.clearledger.security.SecurityUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final ReconciliationReportRepository reconciliationReportRepository;
    private final PaymentEventRepository paymentEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final LedgerService ledgerService;
    private final PaymentService paymentService;
    private final OutboxPublisherService outboxPublisherService;
    private final SecurityUtils securityUtils;

    public AnalyticsService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            CustomerRepository customerRepository,
            ReconciliationReportRepository reconciliationReportRepository,
            PaymentEventRepository paymentEventRepository,
            OutboxEventRepository outboxEventRepository,
            LedgerService ledgerService,
            PaymentService paymentService,
            OutboxPublisherService outboxPublisherService,
            SecurityUtils securityUtils) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.reconciliationReportRepository = reconciliationReportRepository;
        this.paymentEventRepository = paymentEventRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.ledgerService = ledgerService;
        this.paymentService = paymentService;
        this.outboxPublisherService = outboxPublisherService;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(Instant from, Instant to, Long accountId, String statusFilter) {
        User user = securityUtils.getCurrentUser();
        boolean isAdmin = securityUtils.isAdmin(user);

        List<Account> visibleAccounts;
        List<Transaction> baseTxs;
        if (isAdmin) {
            visibleAccounts = accountRepository.findAllByOrderByCreatedAtDesc();
            baseTxs = transactionRepository.findAllByOrderByCreatedAtDesc();
        } else {
            Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
            visibleAccounts = customer == null ? List.of() : accountRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId());
            baseTxs = customer == null ? List.of() : transactionRepository.findByCustomerId(customer.getId());
        }

        List<Transaction> txs = baseTxs.stream()
                .filter(t -> from == null || !t.getCreatedAt().isBefore(from))
                .filter(t -> to == null || !t.getCreatedAt().isAfter(to))
                .filter(t -> accountId == null || t.getSourceAccount().getId().equals(accountId)
                        || t.getDestinationAccount().getId().equals(accountId))
                .filter(t -> statusFilter == null || statusFilter.isBlank()
                        || t.getStatus().name().equalsIgnoreCase(statusFilter))
                .toList();

        BigDecimal totalVolume = ZERO;
        long successCount = 0;
        long failedCount = 0;
        long pendingCount = 0;
        long reversedCount = 0;
        long reviewCount = 0;

        Map<String, Long> statusDist = new LinkedHashMap<>();
        for (TransactionStatus s : TransactionStatus.values()) {
            statusDist.put(s.name(), 0L);
        }

        for (Transaction t : txs) {
            statusDist.merge(t.getStatus().name(), 1L, Long::sum);
            switch (t.getStatus()) {
                case POSTED -> {
                    successCount++;
                    totalVolume = totalVolume.add(t.getAmount());
                }
                case FAILED -> failedCount++;
                case INITIATED, PROCESSING -> pendingCount++;
                case REVERSED -> {
                    reversedCount++;
                    totalVolume = totalVolume.add(t.getAmount());
                }
                case REVIEW_REQUIRED -> {
                    reviewCount++;
                    pendingCount++;
                }
            }
        }

        BigDecimal totalBalance = visibleAccounts.stream()
                .map(Account::getBalance)
                .reduce(ZERO, BigDecimal::add);

        ReconciliationReport latestRecon = reconciliationReportRepository.findTopByOrderByRunAtDesc().orElse(null);
        LedgerSummaryResponse ledgerSummary = ledgerService.getSummary();

        List<AccountSummaryPoint> accountSummaries = visibleAccounts.stream().map(a -> {
            BigDecimal inflow = ZERO;
            BigDecimal outflow = ZERO;
            long count = 0;
            for (Transaction t : txs) {
                if (t.getStatus() == TransactionStatus.FAILED) continue;
                if (t.getDestinationAccount().getId().equals(a.getId())) {
                    inflow = inflow.add(t.getAmount());
                    count++;
                }
                if (t.getSourceAccount().getId().equals(a.getId())) {
                    outflow = outflow.add(t.getAmount());
                    count++;
                }
            }
            return new AccountSummaryPoint(a.getId(), a.getAccountNumber(), a.getAccountName(),
                    a.getBalance(), inflow, outflow, count);
        }).toList();

        List<PaymentResponse> recentPayments = txs.stream()
                .limit(8)
                .map(t -> paymentService.toResponse(t, false))
                .toList();

        return new AnalyticsOverviewResponse(
                totalVolume.setScale(4, RoundingMode.HALF_UP),
                txs.size(),
                successCount,
                failedCount,
                pendingCount,
                reversedCount,
                reviewCount,
                latestRecon != null ? latestRecon.getStatus().name() : "NOT_RUN",
                latestRecon != null ? latestRecon.getRunAt() : null,
                ledgerSummary.totalDebits(),
                ledgerSummary.totalCredits(),
                ledgerSummary.balanced(),
                visibleAccounts.size(),
                totalBalance.setScale(4, RoundingMode.HALF_UP),
                buildBuckets(txs, "DAY"),
                buildBuckets(txs, "WEEK"),
                buildBuckets(txs, "MONTH"),
                statusDist,
                recentPayments,
                accountSummaries,
                getEventSummary()
        );
    }

    @Transactional(readOnly = true)
    public EventMonitoringSummaryResponse getEventSummary() {
        return new EventMonitoringSummaryResponse(
                paymentEventRepository.count(),
                paymentEventRepository.countByProcessingStatus(EventProcessingStatus.PROCESSED),
                paymentEventRepository.countByProcessingStatus(EventProcessingStatus.RETRYING),
                paymentEventRepository.countByProcessingStatus(EventProcessingStatus.FAILED),
                paymentEventRepository.countByProcessingStatus(EventProcessingStatus.DEAD_LETTERED),
                outboxEventRepository.countByStatus(OutboxStatus.PENDING) + outboxEventRepository.countByStatus(OutboxStatus.RETRY_SCHEDULED),
                outboxEventRepository.countByStatus(OutboxStatus.PUBLISHED),
                outboxEventRepository.countByStatus(OutboxStatus.DEAD_LETTERED),
                outboxPublisherService.getTransportMode()
        );
    }

    private List<DailyVolumePoint> buildBuckets(List<Transaction> txs, String granularity) {
        Map<String, BucketAcc> map = new TreeMap<>();
        if ("DAY".equals(granularity)) {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            for (int i = 6; i >= 0; i--) {
                map.put(today.minusDays(i).format(DAY_FMT), new BucketAcc());
            }
        }
        for (Transaction t : txs) {
            LocalDate date = t.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            String key = switch (granularity) {
                case "WEEK" -> date.getYear() + "-W" + String.format("%02d", date.get(WeekFields.of(Locale.UK).weekOfWeekBasedYear()));
                case "MONTH" -> date.format(MONTH_FMT);
                default -> date.format(DAY_FMT);
            };
            BucketAcc acc = map.computeIfAbsent(key, k -> new BucketAcc());
            acc.count++;
            if (t.getStatus() == TransactionStatus.POSTED || t.getStatus() == TransactionStatus.REVERSED) {
                acc.volume = acc.volume.add(t.getAmount());
                acc.successful++;
            } else if (t.getStatus() == TransactionStatus.FAILED) {
                acc.failed++;
            }
        }
        List<DailyVolumePoint> result = new ArrayList<>();
        map.forEach((k, v) -> result.add(new DailyVolumePoint(k, v.volume.setScale(2, RoundingMode.HALF_UP),
                v.count, v.successful, v.failed)));
        return result;
    }

    private static final class BucketAcc {
        BigDecimal volume = ZERO;
        long count = 0;
        long successful = 0;
        long failed = 0;
    }
}
