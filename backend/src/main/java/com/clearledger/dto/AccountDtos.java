package com.clearledger.dto;

import com.clearledger.entity.enums.AccountStatus;
import com.clearledger.entity.enums.AccountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class AccountDtos {
    private AccountDtos() {}

    public record CreateAccountRequest(
            @NotBlank @Size(min = 2, max = 120) String accountName,
            @NotNull AccountType accountType,
            @DecimalMin(value = "0.00") BigDecimal initialDeposit
    ) {}

    public record UpdateAccountStatusRequest(
            @NotNull AccountStatus status
    ) {}

    public record AccountResponse(
            Long id,
            Long customerId,
            String customerName,
            String customerCode,
            String customerEmail,
            String accountNumber,
            String accountName,
            AccountType accountType,
            String currency,
            BigDecimal balance,
            AccountStatus status,
            String ledgerCode,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record BalanceResponse(
            Long accountId,
            String accountNumber,
            String currency,
            BigDecimal availableBalance,
            AccountStatus status,
            Instant asOf
    ) {}
}
