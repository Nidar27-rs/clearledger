package com.clearledger.service;

import com.clearledger.dto.PaymentDtos.CreatePaymentRequest;
import com.clearledger.dto.PaymentDtos.PaymentResponse;
import com.clearledger.entity.Account;
import com.clearledger.entity.Customer;
import com.clearledger.entity.IdempotencyRecord;
import com.clearledger.entity.JournalEntry;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.AccountStatus;
import com.clearledger.entity.enums.IdempotencyStatus;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.entity.enums.TransactionType;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.IdempotencyRecordRepository;
import com.clearledger.repository.JournalEntryRepository;
import com.clearledger.repository.TransactionRepository;
import com.clearledger.security.SecurityUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ACID Internal Payment Processing Engine.
 *
 * Financial Safety Guarantees:
 * - BigDecimal exclusively (scale 4, HALF_UP). Never float/double.
 * - DB-enforced idempotency via unique idempotency_key + SHA-256 request fingerprint.
 * - Deadlock-free pessimistic write locking (always acquires locks in ascending account ID order).
 * - Atomic balance update + balanced double-entry journal posting + outbox event + audit trail.
 * - Immutable posted records: reversals create compensating entries instead of deleting rows.
 */
@Service
public class PaymentService {

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final TransactionRepository transactionRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final LedgerService ledgerService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final PaymentFailureRecorder failureRecorder;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    @Value("${clearledger.payments.review-threshold-amount:500000.00}")
    private BigDecimal reviewThresholdAmount;

    public PaymentService(
            AccountRepository accountRepository,
            CustomerRepository customerRepository,
            TransactionRepository transactionRepository,
            JournalEntryRepository journalEntryRepository,
            IdempotencyRecordRepository idempotencyRecordRepository,
            LedgerService ledgerService,
            OutboxService outboxService,
            AuditService auditService,
            PaymentFailureRecorder failureRecorder,
            SecurityUtils securityUtils,
            ObjectMapper objectMapper) {
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.ledgerService = ledgerService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.failureRecorder = failureRecorder;
        this.securityUtils = securityUtils;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PaymentResponse initiatePayment(CreatePaymentRequest request, String headerIdempotencyKey) {
        User currentUser = securityUtils.getCurrentUser();
        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
        BigDecimal amount = request.amount().setScale(4, RoundingMode.HALF_UP);
        String requestHash = hashRequest(request.sourceAccountId(), request.destinationAccountId(), amount, request.description());

        // 1. Idempotency check BEFORE acquiring account locks
        if (idempotencyKey != null) {
            Optional<IdempotencyRecord> existingOpt = idempotencyRecordRepository.findByIdempotencyKey(idempotencyKey);
            if (existingOpt.isPresent()) {
                IdempotencyRecord existing = existingOpt.get();
                if (!existing.getRequestHash().equals(requestHash)) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_MISMATCH",
                            "This idempotency key was already used with different payment parameters.");
                }
                if (existing.getTransactionId() != null) {
                    Transaction original = transactionRepository.findById(existing.getTransactionId())
                            .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_INCOMPLETE",
                                    "Original transaction for idempotency key could not be loaded."));
                    return toResponse(original, true);
                }
                if (existing.getResponsePayload() != null) {
                    try {
                        PaymentResponse cached = objectMapper.readValue(existing.getResponsePayload(), PaymentResponse.class);
                        return new PaymentResponse(
                                cached.id(), cached.transactionReference(), cached.sourceAccountId(),
                                cached.sourceAccountNumber(), cached.sourceAccountName(), cached.destinationAccountId(),
                                cached.destinationAccountNumber(), cached.destinationAccountName(), cached.amount(),
                                cached.currency(), cached.status(), cached.transactionType(), cached.description(),
                                cached.failureReason(), cached.idempotencyKey(), cached.reversalOfTransactionId(),
                                true, cached.createdAt(), cached.updatedAt(), cached.postedAt()
                        );
                    } catch (JsonProcessingException ignored) {
                        // Fall through to conflict
                    }
                }
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_REQUEST_IN_PROGRESS",
                        "A payment with this idempotency key is already being processed.");
            }
        }

        // 2. Basic structural validation
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            reject(request, idempotencyKey, currentUser, "INVALID_AMOUNT", "Payment amount must be greater than zero.", HttpStatus.BAD_REQUEST);
        }
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            reject(request, idempotencyKey, currentUser, "SELF_TRANSFER_NOT_ALLOWED", "Sender and receiver accounts must be different.", HttpStatus.BAD_REQUEST);
        }

        // 3. Deadlock-free ordered pessimistic write locking
        Long firstLockId = Math.min(request.sourceAccountId(), request.destinationAccountId());
        Long secondLockId = Math.max(request.sourceAccountId(), request.destinationAccountId());

        Account firstLocked = accountRepository.findByIdForUpdate(firstLockId).orElse(null);
        Account secondLocked = accountRepository.findByIdForUpdate(secondLockId).orElse(null);

        Account source = firstLockId.equals(request.sourceAccountId()) ? firstLocked : secondLocked;
        Account dest = firstLockId.equals(request.destinationAccountId()) ? firstLocked : secondLocked;

        if (source == null) {
            reject(request, idempotencyKey, currentUser, "SOURCE_ACCOUNT_NOT_FOUND", "Sender account does not exist.", HttpStatus.NOT_FOUND);
        }
        if (dest == null) {
            reject(request, idempotencyKey, currentUser, "DESTINATION_ACCOUNT_NOT_FOUND", "Receiver account does not exist.", HttpStatus.NOT_FOUND);
        }

        // 4. Ownership check (Admin can transfer between any accounts for operations/testing; Customer only from owned accounts)
        if (!securityUtils.isAdmin(currentUser) && !source.getCustomer().getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_OWNERSHIP_VIOLATION",
                    "You can only initiate transfers from accounts that you own.");
        }

        // 5. Account status validation
        if (source.getStatus() != AccountStatus.ACTIVE) {
            reject(request, idempotencyKey, currentUser, "SOURCE_ACCOUNT_INACTIVE",
                    "Sender account status is " + source.getStatus() + " and cannot send funds.", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (dest.getStatus() != AccountStatus.ACTIVE) {
            reject(request, idempotencyKey, currentUser, "DESTINATION_ACCOUNT_INACTIVE",
                    "Receiver account status is " + dest.getStatus() + " and cannot receive funds.", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        // 6. Sufficient available balance validation (under pessimistic lock!)
        if (source.getBalance().compareTo(amount) < 0) {
            reject(request, idempotencyKey, currentUser, "INSUFFICIENT_BALANCE",
                    "Insufficient available balance. Available: INR " + source.getBalance().setScale(2, RoundingMode.HALF_UP)
                            + ", Required: INR " + amount.setScale(2, RoundingMode.HALF_UP),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }

        // 7. Create transaction record & optional review hold for high-value transfers
        String txRef = generateTransactionRef();
        Instant now = Instant.now();

        Transaction tx = new Transaction();
        tx.setTransactionReference(txRef);
        tx.setSourceAccount(source);
        tx.setDestinationAccount(dest);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setTransactionType(TransactionType.TRANSFER);
        tx.setStatus(TransactionStatus.INITIATED);
        tx.setDescription(request.description() == null || request.description().isBlank()
                ? "Internal transfer to " + dest.getAccountNumber()
                : request.description().trim());
        tx.setIdempotencyKey(idempotencyKey);
        tx.setInitiatedByUserId(currentUser.getId());
        tx.setCreatedAt(now);
        tx.setUpdatedAt(now);
        tx = transactionRepository.save(tx);

        // Emit lifecycle event: PaymentInitiated
        outboxService.enqueuePaymentEvent("PaymentInitiated", txRef, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "currency", "INR"
        ));
        auditService.log("PAYMENT_INITIATED", "TRANSACTION", txRef, Map.of(
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString()
        ));

        // High-value threshold check -> REVIEW_REQUIRED without posting ledger entries yet
        if (amount.compareTo(reviewThresholdAmount) > 0) {
            tx.setStatus(TransactionStatus.REVIEW_REQUIRED);
            tx = transactionRepository.save(tx);
            outboxService.enqueuePaymentEvent("PaymentValidated", txRef, Map.of(
                    "transactionId", tx.getId(),
                    "status", TransactionStatus.REVIEW_REQUIRED.name(),
                    "reason", "Amount exceeds automated threshold INR " + reviewThresholdAmount.toPlainString()
            ));
            auditService.log("PAYMENT_FLAGGED_REVIEW", "TRANSACTION", txRef, Map.of(
                    "amount", amount.toPlainString(),
                    "threshold", reviewThresholdAmount.toPlainString()
            ));
            PaymentResponse response = toResponse(tx, false);
            saveIdempotencyRecord(idempotencyKey, requestHash, currentUser.getId(), tx.getId(), response, HttpStatus.ACCEPTED.value());
            return response;
        }

        // 8. Atomic balance mutation & balanced double-entry posting
        source.setBalance(source.getBalance().subtract(amount));
        dest.setBalance(dest.getBalance().add(amount));
        accountRepository.save(source);
        accountRepository.save(dest);

        tx.setStatus(TransactionStatus.POSTED);
        tx.setPostedAt(now);
        tx = transactionRepository.save(tx);

        ledgerService.postInternalTransfer(tx, source, dest, amount, "TRANSFER", null, null);

        // 9. Transactional outbox event & audit log
        outboxService.enqueuePaymentEvent("PaymentPosted", txRef, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "currency", "INR",
                "status", TransactionStatus.POSTED.name()
        ));
        auditService.log("PAYMENT_POSTED", "TRANSACTION", txRef, Map.of(
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "idempotencyKey", idempotencyKey != null ? idempotencyKey : "NONE"
        ));

        PaymentResponse response = toResponse(tx, false);
        saveIdempotencyRecord(idempotencyKey, requestHash, currentUser.getId(), tx.getId(), response, HttpStatus.CREATED.value());
        return response;
    }

    /**
     * Reverses a POSTED payment using compensating double-entry journal lines.
     * Original transaction and journal entries are NEVER deleted or mutated in amounts.
     */
    @Transactional
    public PaymentResponse reversePayment(Long transactionId, String reason) {
        User currentUser = securityUtils.getCurrentUser();
        Transaction original = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND", "Transaction not found."));

        // Only admins or the sender account owner may request reversal
        if (!securityUtils.isAdmin(currentUser) &&
                !original.getSourceAccount().getCustomer().getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have permission to reverse this payment.");
        }

        if (original.getStatus() != TransactionStatus.POSTED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_REVERSAL_STATUS",
                    "Only POSTED transactions can be reversed. Current status: " + original.getStatus());
        }
        if (original.getTransactionType() == TransactionType.REVERSAL) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REVERSE_REVERSAL",
                    "A reversal transaction cannot itself be reversed.");
        }
        if (transactionRepository.existsByReversalOfTransactionId(original.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REVERSED",
                    "This transaction has already been reversed.");
        }

        // Ordered pessimistic locks on original receiver (now debited) and original sender (now credited)
        Long firstLockId = Math.min(original.getSourceAccount().getId(), original.getDestinationAccount().getId());
        Long secondLockId = Math.max(original.getSourceAccount().getId(), original.getDestinationAccount().getId());
        Account first = accountRepository.findByIdForUpdate(firstLockId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        Account second = accountRepository.findByIdForUpdate(secondLockId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        Account originalSender = firstLockId.equals(original.getSourceAccount().getId()) ? first : second;
        Account originalReceiver = firstLockId.equals(original.getDestinationAccount().getId()) ? first : second;

        BigDecimal amount = original.getAmount();
        if (originalReceiver.getBalance().compareTo(amount) < 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REVERSAL_INSUFFICIENT_FUNDS",
                    "Receiver account no longer has sufficient available balance to reverse INR "
                            + amount.setScale(2, RoundingMode.HALF_UP));
        }

        Instant now = Instant.now();
        String reversalRef = "REV-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String reversalDesc = (reason == null || reason.isBlank())
                ? "Reversal of " + original.getTransactionReference()
                : "Reversal of " + original.getTransactionReference() + ": " + reason.trim();

        // Swap balances back atomically
        originalReceiver.setBalance(originalReceiver.getBalance().subtract(amount));
        originalSender.setBalance(originalSender.getBalance().add(amount));
        accountRepository.save(originalReceiver);
        accountRepository.save(originalSender);

        // Update original transaction status to REVERSED (preserving immutable ledger history!)
        original.setStatus(TransactionStatus.REVERSED);
        transactionRepository.save(original);

        Transaction reversalTx = new Transaction();
        reversalTx.setTransactionReference(reversalRef);
        reversalTx.setSourceAccount(originalReceiver);
        reversalTx.setDestinationAccount(originalSender);
        reversalTx.setAmount(amount);
        reversalTx.setCurrency("INR");
        reversalTx.setStatus(TransactionStatus.POSTED);
        reversalTx.setTransactionType(TransactionType.REVERSAL);
        reversalTx.setDescription(reversalDesc);
        reversalTx.setReversalOfTransactionId(original.getId());
        reversalTx.setInitiatedByUserId(currentUser.getId());
        reversalTx.setCreatedAt(now);
        reversalTx.setUpdatedAt(now);
        reversalTx.setPostedAt(now);
        reversalTx = transactionRepository.save(reversalTx);

        // Link compensating entries to original journal entry IDs
        List<JournalEntry> originalEntries = journalEntryRepository.findByTransactionIdOrderByIdAsc(original.getId());
        Long origDebitId = originalEntries.stream().filter(e -> e.getDebitAmount().compareTo(BigDecimal.ZERO) > 0)
                .map(JournalEntry::getId).findFirst().orElse(null);
        Long origCreditId = originalEntries.stream().filter(e -> e.getCreditAmount().compareTo(BigDecimal.ZERO) > 0)
                .map(JournalEntry::getId).findFirst().orElse(null);

        ledgerService.postInternalTransfer(reversalTx, originalReceiver, originalSender, amount,
                "REVERSAL", origCreditId, origDebitId);

        outboxService.enqueuePaymentEvent("PaymentReversed", reversalRef, Map.of(
                "originalTransactionReference", original.getTransactionReference(),
                "reversalTransactionReference", reversalRef,
                "amount", amount.toPlainString(),
                "currency", "INR",
                "reason", reversalDesc
        ));
        auditService.log("PAYMENT_REVERSED", "TRANSACTION", original.getTransactionReference(), Map.of(
                "reversalReference", reversalRef,
                "amount", amount.toPlainString(),
                "reason", reversalDesc
        ));

        return toResponse(reversalTx, false);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findPayments(String status, Long accountId, String reference, Instant from, Instant to) {
        User currentUser = securityUtils.getCurrentUser();
        List<Transaction> sourceList;
        if (securityUtils.isAdmin(currentUser)) {
            sourceList = transactionRepository.findAllByOrderByCreatedAtDesc();
        } else {
            Customer customer = customerRepository.findByUserId(currentUser.getId()).orElse(null);
            if (customer == null) return List.of();
            sourceList = transactionRepository.findByCustomerId(customer.getId());
        }

        return sourceList.stream()
                .filter(t -> status == null || status.isBlank() || t.getStatus().name().equalsIgnoreCase(status))
                .filter(t -> accountId == null || t.getSourceAccount().getId().equals(accountId)
                        || t.getDestinationAccount().getId().equals(accountId))
                .filter(t -> reference == null || reference.isBlank()
                        || t.getTransactionReference().toLowerCase(Locale.ROOT).contains(reference.toLowerCase(Locale.ROOT)))
                .filter(t -> from == null || !t.getCreatedAt().isBefore(from))
                .filter(t -> to == null || !t.getCreatedAt().isAfter(to))
                .map(t -> toResponse(t, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long id) {
        Transaction tx = transactionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND", "Payment not found."));
        User currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser)) {
            boolean ownsSource = tx.getSourceAccount().getCustomer().getUser().getId().equals(currentUser.getId());
            boolean ownsDest = tx.getDestinationAccount().getCustomer().getUser().getId().equals(currentUser.getId());
            if (!ownsSource && !ownsDest) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have permission to view this payment.");
            }
        }
        return toResponse(tx, false);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getAccountTransactions(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        User currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser) && !account.getCustomer().getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not own this account.");
        }
        return transactionRepository.findByAccountId(accountId).stream()
                .map(t -> toResponse(t, false))
                .toList();
    }

    private void reject(CreatePaymentRequest request, String idempotencyKey, User user,
                        String code, String message, HttpStatus status) {
        failureRecorder.recordFailure(
                request.sourceAccountId(), request.destinationAccountId(), request.amount(),
                request.description(), idempotencyKey, user.getId(),
                user.getEmail(), user.getRole().name(), code, message);
        throw new ApiException(status, code, message);
    }

    private void saveIdempotencyRecord(String key, String requestHash, Long userId, Long txId,
                                       PaymentResponse response, int httpStatus) {
        if (key == null) return;
        IdempotencyRecord record = new IdempotencyRecord();
        record.setIdempotencyKey(key);
        record.setRequestHash(requestHash);
        record.setUserId(userId);
        record.setTransactionId(txId);
        record.setHttpStatus(httpStatus);
        record.setStatus(IdempotencyStatus.COMPLETED);
        try {
            record.setResponsePayload(objectMapper.writeValueAsString(response));
        } catch (JsonProcessingException ignored) {
            record.setResponsePayload(null);
        }
        idempotencyRecordRepository.save(record);
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        if (headerKey != null && !headerKey.isBlank()) return headerKey.trim();
        if (bodyKey != null && !bodyKey.isBlank()) return bodyKey.trim();
        return null;
    }

    private String hashRequest(Long srcId, Long dstId, BigDecimal amount, String description) {
        String raw = srcId + "|" + dstId + "|" + amount.stripTrailingZeros().toPlainString()
                + "|" + (description == null ? "" : description.trim());
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            return String.valueOf(raw.hashCode());
        }
    }

    private String generateTransactionRef() {
        return "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    public PaymentResponse toResponse(Transaction t, boolean idempotentReplay) {
        return new PaymentResponse(
                t.getId(),
                t.getTransactionReference(),
                t.getSourceAccount().getId(),
                t.getSourceAccount().getAccountNumber(),
                t.getSourceAccount().getAccountName(),
                t.getDestinationAccount().getId(),
                t.getDestinationAccount().getAccountNumber(),
                t.getDestinationAccount().getAccountName(),
                t.getAmount(),
                t.getCurrency(),
                t.getStatus(),
                t.getTransactionType(),
                t.getDescription(),
                t.getFailureReason(),
                t.getIdempotencyKey(),
                t.getReversalOfTransactionId(),
                idempotentReplay,
                t.getCreatedAt(),
                t.getUpdatedAt(),
                t.getPostedAt()
        );
    }
}
