package com.clearledger.service;

import com.clearledger.entity.OutboxEvent;
import com.clearledger.entity.PaymentEvent;
import com.clearledger.entity.enums.EventProcessingStatus;
import com.clearledger.entity.enums.OutboxStatus;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.OutboxEventRepository;
import com.clearledger.repository.PaymentEventRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls pending outbox events and publishes them reliably via Apache Kafka when enabled,
 * or via the in-process transactional dispatcher in local standalone mode.
 * Implements bounded exponential retry and dead-letter routing.
 */
@Service
public class OutboxPublisherService {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxEventRepository outboxEventRepository;
    private final PaymentEventRepository paymentEventRepository;
    private final PaymentEventConsumerService consumerService;
    private final AuditService auditService;

    @Autowired(required = false)
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${clearledger.kafka.enabled:false}")
    private boolean kafkaEnabled;

    @Value("${clearledger.kafka.topic.dlt:clearledger.payment.events.dlt}")
    private String dltTopic;

    @Value("${clearledger.kafka.outbox.batch-size:50}")
    private int batchSize;

    public OutboxPublisherService(
            OutboxEventRepository outboxEventRepository,
            PaymentEventRepository paymentEventRepository,
            PaymentEventConsumerService consumerService,
            AuditService auditService) {
        this.outboxEventRepository = outboxEventRepository;
        this.paymentEventRepository = paymentEventRepository;
        this.consumerService = consumerService;
        this.auditService = auditService;
    }

    @Scheduled(fixedDelayString = "${clearledger.kafka.outbox.poll-interval-ms:2000}")
    public void scheduledPublish() {
        publishPendingEvents();
    }

    @Transactional
    public int publishPendingEvents() {
        List<OutboxEvent> batch = outboxEventRepository.findReadyForPublish(
                Instant.now(), PageRequest.of(0, batchSize));
        int published = 0;
        for (OutboxEvent event : batch) {
            if (dispatchSingle(event)) {
                published++;
            }
        }
        return published;
    }

    @Transactional
    public PaymentEvent retryEvent(Long paymentEventId) {
        PaymentEvent pe = paymentEventRepository.findById(paymentEventId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Payment event not found."));

        Optional<OutboxEvent> outboxOpt = outboxEventRepository.findByEventId(pe.getEventId());
        if (outboxOpt.isPresent()) {
            OutboxEvent outbox = outboxOpt.get();
            outbox.setStatus(OutboxStatus.PENDING);
            outbox.setNextRetryAt(null);
            outboxEventRepository.save(outbox);
            dispatchSingle(outbox);
        } else {
            consumerService.processIncomingEvent(pe.getTopic(), pe.getPayload(), pe.getDeliveryChannel());
        }

        auditService.log("EVENT_MANUAL_RETRY", "PAYMENT_EVENT", pe.getEventId(),
                Map.of("eventType", pe.getEventType(), "previousStatus", pe.getProcessingStatus().name()));

        return paymentEventRepository.findByEventId(pe.getEventId()).orElse(pe);
    }

    private boolean dispatchSingle(OutboxEvent event) {
        try {
            if (kafkaEnabled && kafkaTemplate != null) {
                kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
            } else {
                consumerService.processIncomingEvent(event.getTopic(), event.getPayload(), "IN_PROCESS_OUTBOX");
            }
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(Instant.now());
            event.setLastError(null);
            outboxEventRepository.save(event);
            return true;
        } catch (Exception ex) {
            int nextRetry = event.getRetryCount() + 1;
            event.setRetryCount(nextRetry);
            event.setLastError(truncate(ex.getMessage(), 950));
            if (nextRetry >= event.getMaxRetries()) {
                event.setStatus(OutboxStatus.DEAD_LETTERED);
                routeToDlt(event, ex.getMessage());
                log.error("Outbox event {} exceeded max retries and moved to DLT {}", event.getEventId(), dltTopic);
            } else {
                long backoffSeconds = Math.min(60L, (long) Math.pow(2, nextRetry));
                event.setStatus(OutboxStatus.RETRY_SCHEDULED);
                event.setNextRetryAt(Instant.now().plusSeconds(backoffSeconds));
                log.warn("Outbox publish failed for {} (attempt {}/{}), retrying in {}s",
                        event.getEventId(), nextRetry, event.getMaxRetries(), backoffSeconds);
            }
            outboxEventRepository.save(event);
            return false;
        }
    }

    private void routeToDlt(OutboxEvent event, String errorMessage) {
        if (kafkaEnabled && kafkaTemplate != null) {
            try {
                kafkaTemplate.send(dltTopic, event.getPartitionKey(), event.getPayload()).get(3, TimeUnit.SECONDS);
            } catch (Exception dltEx) {
                log.error("Failed to send {} to Kafka DLT: {}", event.getEventId(), dltEx.getMessage());
            }
        }
        consumerService.recordDeadLetter(
                event.getEventId(),
                event.getEventType(),
                dltTopic,
                event.getAggregateId(),
                event.getPayload(),
                kafkaEnabled ? "KAFKA_DLT" : "IN_PROCESS_DLT",
                event.getRetryCount(),
                errorMessage
        );
    }

    public String getTransportMode() {
        return (kafkaEnabled && kafkaTemplate != null) ? "APACHE_KAFKA" : "IN_PROCESS_OUTBOX";
    }

    public boolean isKafkaEnabled() {
        return kafkaEnabled && kafkaTemplate != null;
    }

    private String truncate(String s, int max) {
        if (s == null) return "Unknown error";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
