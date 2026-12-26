package com.clearledger.dto;

import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.entity.enums.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {
    private PaymentDtos() {}

    public record CreatePaymentRequest(
            @NotNull Long sourceAccountId,
            @NotNull Long destinationAccountId,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            @Digits(integer = 15, fraction = 4, message = "Amount supports up to 4 decimal places")
            BigDecimal amount,
            @Size(max = 255) String description,
            @Size(max = 128) String idempotencyKey
    ) {}

    public record ReversePaymentRequest(
            @Size(max = 255) String reason
    ) {}

    public record PaymentResponse(
            Long id,
            String transactionReference,
            Long sourceAccountId,
            String sourceAccountNumber,
            String sourceAccountName,
            Long destinationAccountId,
            String destinationAccountNumber,
            String destinationAccountName,
            BigDecimal amount,
            String currency,
            TransactionStatus status,
            TransactionType transactionType,
            String description,
            String failureReason,
            String idempotencyKey,
            Long reversalOfTransactionId,
            boolean idempotentReplay,
            Instant createdAt,
            Instant updatedAt,
            Instant postedAt
    ) {}
}
