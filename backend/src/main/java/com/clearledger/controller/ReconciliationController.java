package com.clearledger.controller;

import com.clearledger.dto.OperationsDtos.ReconciliationReportResponse;
import com.clearledger.service.OutboxPublisherService;
import com.clearledger.service.ReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reconciliation")
@Tag(name = "Reconciliation", description = "Automated ledger-vs-balance reconciliation (Admin only)")
public class ReconciliationController {

    private final ReconciliationService reconciliationService;
    private final OutboxPublisherService outboxPublisherService;

    public ReconciliationController(ReconciliationService reconciliationService, OutboxPublisherService outboxPublisherService) {
        this.reconciliationService = reconciliationService;
        this.outboxPublisherService = outboxPublisherService;
    }

    @PostMapping("/run")
    @Operation(summary = "Run automated reconciliation engine (Admin only)")
    public ResponseEntity<ReconciliationReportResponse> run() {
        ReconciliationReportResponse report = reconciliationService.runReconciliation(null);
        outboxPublisherService.publishPendingEvents();
        return ResponseEntity.ok(report);
    }

    @GetMapping("/reports")
    @Operation(summary = "List reconciliation report history (Admin only)")
    public ResponseEntity<List<ReconciliationReportResponse>> getReports() {
        return ResponseEntity.ok(reconciliationService.getReports());
    }
}
