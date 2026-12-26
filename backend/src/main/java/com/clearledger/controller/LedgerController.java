package com.clearledger.controller;

import com.clearledger.dto.OperationsDtos.JournalEntryResponse;
import com.clearledger.dto.OperationsDtos.LedgerSummaryResponse;
import com.clearledger.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ledger")
@Tag(name = "Financial Ledger", description = "Immutable double-entry journal entries and balance invariants")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Get global double-entry debit/credit balance summary")
    public ResponseEntity<LedgerSummaryResponse> getSummary() {
        return ResponseEntity.ok(ledgerService.getSummary());
    }

    @GetMapping("/entries")
    @Operation(summary = "List visible immutable journal entries")
    public ResponseEntity<List<JournalEntryResponse>> getAllEntries() {
        return ResponseEntity.ok(ledgerService.getAllEntries());
    }

    @GetMapping("/{accountId}")
    @Operation(summary = "Get double-entry ledger entries for a bank account")
    public ResponseEntity<List<JournalEntryResponse>> getByAccount(@PathVariable Long accountId) {
        return ResponseEntity.ok(ledgerService.getEntriesByAccount(accountId));
    }

    @GetMapping("/transactions/{transactionId}")
    @Operation(summary = "Get balanced journal pair for a specific transaction")
    public ResponseEntity<List<JournalEntryResponse>> getByTransaction(@PathVariable Long transactionId) {
        return ResponseEntity.ok(ledgerService.getEntriesByTransaction(transactionId));
    }
}
