package com.clearledger.controller;

import com.clearledger.dto.PaymentDtos.CreatePaymentRequest;
import com.clearledger.dto.PaymentDtos.PaymentResponse;
import com.clearledger.dto.PaymentDtos.ReversePaymentRequest;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.service.OutboxPublisherService;
import com.clearledger.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "ACID payment processing, idempotency, and compensating reversals")
public class PaymentController {

    private final PaymentService paymentService;
    private final OutboxPublisherService outboxPublisherService;

    public PaymentController(PaymentService paymentService, OutboxPublisherService outboxPublisherService) {
        this.paymentService = paymentService;
        this.outboxPublisherService = outboxPublisherService;
    }

    @PostMapping
    @Operation(summary = "Initiate an internal account-to-account INR payment")
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String altIdempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {

        String resolvedHeader = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey : altIdempotencyKey;
        PaymentResponse response = paymentService.initiatePayment(request, resolvedHeader);

        // Trigger outbox dispatcher post-commit for snappy UX (scheduler also guarantees delivery)
        if (!response.idempotentReplay()) {
            outboxPublisherService.publishPendingEvents();
        }

        HttpStatus status = response.idempotentReplay()
                ? HttpStatus.OK
                : (response.status() == TransactionStatus.REVIEW_REQUIRED ? HttpStatus.ACCEPTED : HttpStatus.CREATED);

        return ResponseEntity.status(status)
                .header("X-Idempotent-Replay", String.valueOf(response.idempotentReplay()))
                .header("Idempotency-Key", response.idempotencyKey() != null ? response.idempotencyKey() : "")
                .body(response);
    }

    @GetMapping
    @Operation(summary = "List payments with optional filters")
    public ResponseEntity<List<PaymentResponse>> listPayments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String reference,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return ResponseEntity.ok(paymentService.findPayments(status, accountId, reference, from, to));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a payment by transaction ID")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.getPaymentById(id));
    }

    @PostMapping("/{id}/reverse")
    @Operation(summary = "Reverse a POSTED payment via compensating double-entry journal lines")
    public ResponseEntity<PaymentResponse> reversePayment(
            @PathVariable Long id,
            @RequestBody(required = false) ReversePaymentRequest request) {
        String reason = request != null ? request.reason() : null;
        PaymentResponse response = paymentService.reversePayment(id, reason);
        outboxPublisherService.publishPendingEvents();
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
