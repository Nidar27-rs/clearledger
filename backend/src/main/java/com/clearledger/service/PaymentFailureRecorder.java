package com.clearledger.service;

import com.clearledger.entity.Account;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.entity.enums.TransactionType;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records failed payment attempts, outbox PaymentFailed events, and audit trail entries
 * in a separate REQUIRES_NEW transaction so rejection telemetry persists even when the
 * caller rolls back and returns an HTTP 4xx error.
 */
@Service
public class PaymentFailureRecorder {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final OutboxService outboxService;
    private final AuditService auditService;

    public PaymentFailureRecorder(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            OutboxService outboxService,
            AuditService auditService) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.outboxService = outboxService;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaction recordFailure(Long sourceId, Long destId, BigDecimal amount, String description,
                                     String idempotencyKey, Long userId, String actorEmail, String actorRole,
                                     String errorCode, String failureReason) {
        Account source = accountRepository.findById(sourceId).orElse(null);
        Account dest = accountRepository.findById(destId).orElse(null);
        if (source == null || dest == null || sourceId.equals(destId) || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            auditService.logAs(actorEmail, actorRole, "PAYMENT_REJECTED", "PAYMENT",
                    idempotencyKey != null ? idempotencyKey : "N/A",
                    Map.of("errorCode", errorCode, "reason", failureReason), null);
            return null;
        }

        String ref = "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        Transaction tx = new Transaction();
        tx.setTransactionReference(ref);
        tx.setSourceAccount(source);
        tx.setDestinationAccount(dest);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setStatus(TransactionStatus.FAILED);
        tx.setTransactionType(TransactionType.TRANSFER);
        tx.setDescription(description);
        tx.setFailureReason(failureReason);
        tx.setIdempotencyKey(idempotencyKey);
        tx.setInitiatedByUserId(userId);
        tx.setCreatedAt(Instant.now());
        tx.setUpdatedAt(Instant.now());
        tx = transactionRepository.save(tx);

        outboxService.enqueuePaymentEvent("PaymentFailed", ref, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "currency", "INR",
                "errorCode", errorCode,
                "reason", failureReason
        ));

        auditService.logAs(actorEmail, actorRole, "PAYMENT_FAILED", "TRANSACTION", ref,
                Map.of(
                        "sourceAccount", source.getAccountNumber(),
                        "destinationAccount", dest.getAccountNumber(),
                        "amount", amount.toPlainString(),
                        "errorCode", errorCode,
                        "reason", failureReason
                ), null);
        return tx;
    }
}
