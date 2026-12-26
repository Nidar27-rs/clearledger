package com.clearledger.service;

import com.clearledger.dto.AccountDtos.AccountResponse;
import com.clearledger.dto.AccountDtos.BalanceResponse;
import com.clearledger.dto.AccountDtos.CreateAccountRequest;
import com.clearledger.entity.Account;
import com.clearledger.entity.Customer;
import com.clearledger.entity.LedgerAccount;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.AccountStatus;
import com.clearledger.entity.enums.Role;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.LedgerAccountRepository;
import com.clearledger.security.SecurityUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final LedgerAccountRepository ledgerAccountRepository;
    private final LedgerService ledgerService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    public AccountService(
            AccountRepository accountRepository,
            CustomerRepository customerRepository,
            LedgerAccountRepository ledgerAccountRepository,
            LedgerService ledgerService,
            AuditService auditService,
            SecurityUtils securityUtils) {
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.ledgerAccountRepository = ledgerAccountRepository;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
        this.securityUtils = securityUtils;
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        User user = securityUtils.getCurrentUser();
        Customer customer = customerRepository.findByUserId(user.getId()).orElseGet(() -> {
            Customer c = new Customer();
            c.setUser(user);
            c.setCustomerCode("CUST-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
            c.setKycStatus("VERIFIED");
            return customerRepository.save(c);
        });

        BigDecimal initialDeposit = request.initialDeposit() == null
                ? ZERO
                : request.initialDeposit().setScale(4, RoundingMode.HALF_UP);

        if (initialDeposit.compareTo(ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DEPOSIT", "Initial deposit cannot be negative.");
        }

        Account account = new Account();
        account.setCustomer(customer);
        account.setAccountNumber(generateUniqueAccountNumber());
        account.setAccountName(request.accountName().trim());
        account.setAccountType(request.accountType());
        account.setCurrency("INR");
        account.setBalance(initialDeposit);
        account.setStatus(AccountStatus.ACTIVE);
        account = accountRepository.save(account);

        LedgerAccount ledgerAccount = ledgerService.createCustomerLedgerAccount(account);
        if (initialDeposit.compareTo(ZERO) > 0) {
            String fundingRef = "FND-" + account.getAccountNumber() + "-" + System.currentTimeMillis() % 10000;
            ledgerService.postOpeningFunding(account, initialDeposit, fundingRef, Instant.now());
        }

        auditService.log("ACCOUNT_CREATED", "ACCOUNT", account.getAccountNumber(),
                Map.of(
                        "accountName", account.getAccountName(),
                        "accountType", account.getAccountType().name(),
                        "initialDeposit", initialDeposit.toPlainString(),
                        "currency", "INR"
                ));

        return toResponse(account, ledgerAccount.getLedgerCode());
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getAccountsForCurrentUser() {
        User user = securityUtils.getCurrentUser();
        List<Account> accounts;
        if (user.getRole() == Role.ROLE_ADMIN) {
            accounts = accountRepository.findAllByOrderByCreatedAtDesc();
        } else {
            Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
            if (customer == null) return List.of();
            accounts = accountRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId());
        }
        return accounts.stream().map(this::toResponse).toList();
    }

    /**
     * Returns directory of active recipient accounts (masked/public info) so customers
     * can select another account as payment destination without exposing private balances.
     */
    @Transactional(readOnly = true)
    public List<AccountResponse> getRecipientDirectory() {
        return accountRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(a -> a.getStatus() == AccountStatus.ACTIVE)
                .map(a -> new AccountResponse(
                        a.getId(),
                        a.getCustomer().getId(),
                        a.getCustomer().getUser().getFullName(),
                        a.getCustomer().getCustomerCode(),
                        null,
                        a.getAccountNumber(),
                        a.getAccountName(),
                        a.getAccountType(),
                        a.getCurrency(),
                        null,
                        a.getStatus(),
                        null,
                        a.getCreatedAt(),
                        a.getUpdatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountById(Long id) {
        Account account = getAuthorizedAccount(id);
        return toResponse(account);
    }

    @Transactional(readOnly = true)
    public BalanceResponse getBalance(Long id) {
        Account account = getAuthorizedAccount(id);
        return new BalanceResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getCurrency(),
                account.getBalance(),
                account.getStatus(),
                Instant.now()
        );
    }

    @Transactional
    public AccountResponse updateStatus(Long id, AccountStatus status) {
        User currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Only administrators can change account status.");
        }
        Account account = accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        AccountStatus previous = account.getStatus();
        account.setStatus(status);
        account = accountRepository.save(account);
        auditService.log("ACCOUNT_STATUS_UPDATED", "ACCOUNT", account.getAccountNumber(),
                Map.of("previousStatus", previous.name(), "newStatus", status.name()));
        return toResponse(account);
    }

    public Account getAuthorizedAccount(Long id) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        User currentUser = securityUtils.getCurrentUser();
        if (!securityUtils.isAdmin(currentUser) && !account.getCustomer().getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have permission to view this account.");
        }
        return account;
    }

    private String generateUniqueAccountNumber() {
        String candidate;
        do {
            long num = 1000000000L + Math.abs(RANDOM.nextLong() % 8999999999L);
            candidate = "CL00" + num;
        } while (accountRepository.existsByAccountNumber(candidate));
        return candidate;
    }

    public AccountResponse toResponse(Account a) {
        String ledgerCode = ledgerAccountRepository.findByAccountId(a.getId())
                .map(LedgerAccount::getLedgerCode)
                .orElse("2000-" + a.getAccountNumber());
        return toResponse(a, ledgerCode);
    }

    public AccountResponse toResponse(Account a, String ledgerCode) {
        return new AccountResponse(
                a.getId(),
                a.getCustomer().getId(),
                a.getCustomer().getUser().getFullName(),
                a.getCustomer().getCustomerCode(),
                a.getCustomer().getUser().getEmail(),
                a.getAccountNumber(),
                a.getAccountName(),
                a.getAccountType(),
                a.getCurrency(),
                a.getBalance(),
                a.getStatus(),
                ledgerCode,
                a.getCreatedAt(),
                a.getUpdatedAt()
        );
    }
}
