package com.clearledger.controller;

import com.clearledger.dto.AccountDtos.AccountResponse;
import com.clearledger.dto.AccountDtos.BalanceResponse;
import com.clearledger.dto.AccountDtos.CreateAccountRequest;
import com.clearledger.dto.AccountDtos.UpdateAccountStatusRequest;
import com.clearledger.dto.PaymentDtos.PaymentResponse;
import com.clearledger.service.AccountService;
import com.clearledger.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Accounts", description = "Simulated INR bank account management")
public class AccountController {

    private final AccountService accountService;
    private final PaymentService paymentService;

    public AccountController(AccountService accountService, PaymentService paymentService) {
        this.accountService = accountService;
        this.paymentService = paymentService;
    }

    @PostMapping
    @Operation(summary = "Create a new simulated INR bank account")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createAccount(request));
    }

    @GetMapping
    @Operation(summary = "List visible bank accounts for current user (or all for admin)")
    public ResponseEntity<List<AccountResponse>> list() {
        return ResponseEntity.ok(accountService.getAccountsForCurrentUser());
    }

    @GetMapping("/directory")
    @Operation(summary = "List active recipient accounts (masked, no balances)")
    public ResponseEntity<List<AccountResponse>> directory() {
        return ResponseEntity.ok(accountService.getRecipientDirectory());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get account details by ID")
    public ResponseEntity<AccountResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(accountService.getAccountById(id));
    }

    @GetMapping("/{id}/balance")
    @Operation(summary = "Get available INR balance for an account")
    public ResponseEntity<BalanceResponse> getBalance(@PathVariable Long id) {
        return ResponseEntity.ok(accountService.getBalance(id));
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "Get transaction history for an account")
    public ResponseEntity<List<PaymentResponse>> getTransactions(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.getAccountTransactions(id));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update account status (Admin only)")
    public ResponseEntity<AccountResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ResponseEntity.ok(accountService.updateStatus(id, request.status()));
    }
}
