package com.clearledger.controller;

import com.clearledger.dto.OperationsDtos.AnalyticsOverviewResponse;
import com.clearledger.dto.OperationsDtos.AuditLogResponse;
import com.clearledger.dto.OperationsDtos.SystemSettingsResponse;
import com.clearledger.service.AnalyticsService;
import com.clearledger.service.AuditService;
import com.clearledger.service.OutboxPublisherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Tag(name = "Operations & Analytics", description = "Audit logs, analytics overview, and platform configuration")
public class OperationsController {

    private final AuditService auditService;
    private final AnalyticsService analyticsService;
    private final OutboxPublisherService outboxPublisherService;
    private final Environment environment;

    @Value("${clearledger.kafka.topic.payment-events:clearledger.payment.events}")
    private String paymentTopic;

    @Value("${clearledger.kafka.topic.reconciliation-events:clearledger.reconciliation.events}")
    private String reconciliationTopic;

    @Value("${clearledger.kafka.topic.dlt:clearledger.payment.events.dlt}")
    private String dltTopic;

    @Value("${clearledger.payments.review-threshold-amount:500000.00}")
    private BigDecimal reviewThreshold;

    @Value("${clearledger.kafka.outbox.poll-interval-ms:2000}")
    private long pollIntervalMs;

    public OperationsController(
            AuditService auditService,
            AnalyticsService analyticsService,
            OutboxPublisherService outboxPublisherService,
            Environment environment) {
        this.auditService = auditService;
        this.analyticsService = analyticsService;
        this.outboxPublisherService = outboxPublisherService;
        this.environment = environment;
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Query immutable audit trail (Admin only)")
    public ResponseEntity<List<AuditLogResponse>> auditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String referenceId) {
        return ResponseEntity.ok(auditService.findLogs(action, actor, referenceId));
    }

    @GetMapping("/analytics/overview")
    @Operation(summary = "Get real-time dashboard metrics, volume trends, and status distribution")
    public ResponseEntity<AnalyticsOverviewResponse> overview(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(analyticsService.getOverview(from, to, accountId, status));
    }

    @GetMapping("/settings")
    @Operation(summary = "Get non-sensitive platform runtime configuration")
    public ResponseEntity<SystemSettingsResponse> settings() {
        String[] profiles = environment.getActiveProfiles();
        String dbMode = profiles.length > 0 ? String.join(",", profiles).toUpperCase() : "LOCAL";
        return ResponseEntity.ok(new SystemSettingsResponse(
                "ClearLedger",
                "INR",
                dbMode,
                outboxPublisherService.isKafkaEnabled(),
                paymentTopic,
                reconciliationTopic,
                dltTopic,
                reviewThreshold,
                pollIntervalMs,
                "JWT Bearer (BCrypt + RBAC)"
        ));
    }
}
