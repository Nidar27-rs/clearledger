package com.clearledger.controller;

import com.clearledger.dto.OperationsDtos.EventMonitoringSummaryResponse;
import com.clearledger.dto.OperationsDtos.OutboxEventResponse;
import com.clearledger.dto.OperationsDtos.PaymentEventResponse;
import com.clearledger.entity.OutboxEvent;
import com.clearledger.entity.PaymentEvent;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.OutboxEventRepository;
import com.clearledger.repository.PaymentEventRepository;
import com.clearledger.service.AnalyticsService;
import com.clearledger.service.OutboxPublisherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/events")
@Tag(name = "Event Monitoring", description = "Kafka domain events, transactional outbox, retries, and DLT")
public class EventController {

    private final PaymentEventRepository paymentEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final OutboxPublisherService outboxPublisherService;
    private final AnalyticsService analyticsService;

    public EventController(
            PaymentEventRepository paymentEventRepository,
            OutboxEventRepository outboxEventRepository,
            OutboxPublisherService outboxPublisherService,
            AnalyticsService analyticsService) {
        this.paymentEventRepository = paymentEventRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.outboxPublisherService = outboxPublisherService;
        this.analyticsService = analyticsService;
    }

    @GetMapping
    @Operation(summary = "List processed/tracked domain events")
    public ResponseEntity<List<PaymentEventResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String reference) {
        List<PaymentEventResponse> results = paymentEventRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(e -> status == null || status.isBlank() || e.getProcessingStatus().name().equalsIgnoreCase(status))
                .filter(e -> eventType == null || eventType.isBlank() || e.getEventType().equalsIgnoreCase(eventType))
                .filter(e -> reference == null || reference.isBlank() ||
                        (e.getTransactionReference() != null &&
                                e.getTransactionReference().toLowerCase(Locale.ROOT).contains(reference.toLowerCase(Locale.ROOT))))
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(results);
    }

    @GetMapping("/summary")
    @Operation(summary = "Get event pipeline and outbox statistics")
    public ResponseEntity<EventMonitoringSummaryResponse> summary() {
        return ResponseEntity.ok(analyticsService.getEventSummary());
    }

    @GetMapping("/outbox")
    @Operation(summary = "List transactional outbox records")
    public ResponseEntity<List<OutboxEventResponse>> outbox() {
        return ResponseEntity.ok(outboxEventRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(this::toOutboxResponse)
                .toList());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a specific event by ID")
    public ResponseEntity<PaymentEventResponse> getById(@PathVariable Long id) {
        PaymentEvent event = paymentEventRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
        return ResponseEntity.ok(toResponse(event));
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "Retry processing a failed/DLT event (Admin only)")
    public ResponseEntity<PaymentEventResponse> retry(@PathVariable Long id) {
        return ResponseEntity.ok(toResponse(outboxPublisherService.retryEvent(id)));
    }

    private PaymentEventResponse toResponse(PaymentEvent e) {
        return new PaymentEventResponse(
                e.getId(), e.getEventId(), e.getEventType(), e.getTopic(),
                e.getTransactionReference(), e.getPayload(), e.getDeliveryChannel(),
                e.getProcessingStatus(), e.getRetryCount(), e.getErrorMessage(),
                e.getCreatedAt(), e.getProcessedAt()
        );
    }

    private OutboxEventResponse toOutboxResponse(OutboxEvent o) {
        return new OutboxEventResponse(
                o.getId(), o.getEventId(), o.getEventType(), o.getTopic(),
                o.getAggregateId(), o.getStatus(), o.getRetryCount(),
                o.getLastError(), o.getCreatedAt(), o.getPublishedAt()
        );
    }
}
