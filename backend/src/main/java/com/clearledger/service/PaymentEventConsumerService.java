package com.clearledger.service;

import com.clearledger.entity.PaymentEvent;
import com.clearledger.entity.enums.EventProcessingStatus;
import com.clearledger.repository.PaymentEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application-level idempotent event consumer.
 * Kafka provides at-least-once delivery; uniqueness of event_id in payment_events guarantees
 * duplicate deliveries are safely ignored without repeating side effects.
 */
@Service
public class PaymentEventConsumerService {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumerService.class);

    private final PaymentEventRepository paymentEventRepository;
    private final ObjectMapper objectMapper;

    public PaymentEventConsumerService(PaymentEventRepository paymentEventRepository, ObjectMapper objectMapper) {
        this.paymentEventRepository = paymentEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PaymentEvent processIncomingEvent(String topic, String rawPayload, String deliveryChannel) {
        String eventId = null;
        String eventType = "UnknownEvent";
        String txRef = null;
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            eventId = textOrNull(root, "eventId");
            eventType = textOrDefault(root, "eventType", "UnknownEvent");
            txRef = textOrNull(root, "transactionReference");
            if (txRef == null) {
                txRef = textOrNull(root, "aggregateId");
            }
        } catch (Exception ex) {
            log.warn("Malformed event payload received on topic {}", topic);
            eventId = "MALFORMED-" + System.nanoTime();
        }

        if (eventId == null || eventId.isBlank()) {
            eventId = "MISSING-ID-" + System.nanoTime();
        }

        Optional<PaymentEvent> existing = paymentEventRepository.findByEventId(eventId);
        if (existing.isPresent()) {
            PaymentEvent evt = existing.get();
            if (evt.getProcessingStatus() == EventProcessingStatus.PROCESSED) {
                log.info("Idempotent consumer skipped duplicate eventId={}", eventId);
                return evt;
            }
            evt.setRetryCount(evt.getRetryCount() + 1);
            evt.setProcessingStatus(EventProcessingStatus.PROCESSED);
            evt.setErrorMessage(null);
            evt.setProcessedAt(Instant.now());
            return paymentEventRepository.save(evt);
        }

        PaymentEvent event = new PaymentEvent();
        event.setEventId(eventId);
        event.setEventType(eventType);
        event.setTopic(topic);
        event.setTransactionReference(txRef);
        event.setPayload(rawPayload);
        event.setDeliveryChannel(deliveryChannel);
        event.setProcessingStatus(EventProcessingStatus.PROCESSED);
        event.setRetryCount(0);
        event.setCreatedAt(Instant.now());
        event.setProcessedAt(Instant.now());
        return paymentEventRepository.save(event);
    }

    @Transactional
    public PaymentEvent recordDeadLetter(String eventId, String eventType, String topic,
                                         String txRef, String rawPayload, String deliveryChannel,
                                         int retryCount, String errorMessage) {
        PaymentEvent event = paymentEventRepository.findByEventId(eventId).orElseGet(() -> {
            PaymentEvent created = new PaymentEvent();
            created.setEventId(eventId);
            created.setEventType(eventType);
            created.setTopic(topic);
            created.setTransactionReference(txRef);
            created.setPayload(rawPayload);
            created.setDeliveryChannel(deliveryChannel);
            created.setCreatedAt(Instant.now());
            return created;
        });
        event.setRetryCount(retryCount);
        event.setProcessingStatus(EventProcessingStatus.DEAD_LETTERED);
        event.setErrorMessage(truncate(errorMessage, 980));
        event.setProcessedAt(Instant.now());
        return paymentEventRepository.save(event);
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return child != null && !child.isNull() ? child.asText() : null;
    }

    private String textOrDefault(JsonNode node, String field, String defaultValue) {
        String val = textOrNull(node, field);
        return val != null && !val.isBlank() ? val : defaultValue;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
