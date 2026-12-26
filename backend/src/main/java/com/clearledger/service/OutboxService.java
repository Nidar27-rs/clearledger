package com.clearledger.service;

import com.clearledger.entity.OutboxEvent;
import com.clearledger.entity.enums.OutboxStatus;
import com.clearledger.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes domain events into the transactional outbox table inside the caller's ACID transaction.
 * Guarantees no event loss or ghost events when database commits roll back.
 */
@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Value("${clearledger.kafka.topic.payment-events:clearledger.payment.events}")
    private String paymentTopic;

    @Value("${clearledger.kafka.topic.reconciliation-events:clearledger.reconciliation.events}")
    private String reconciliationTopic;

    @Value("${clearledger.kafka.outbox.max-retries:5}")
    private int maxRetries;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public OutboxEvent enqueuePaymentEvent(String eventType, String transactionReference, Map<String, Object> body) {
        return enqueue("PAYMENT", transactionReference, eventType, paymentTopic, transactionReference, body);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public OutboxEvent enqueueReconciliationEvent(String reportReference, Map<String, Object> body) {
        return enqueue("RECONCILIATION", reportReference, "ReconciliationCompleted", reconciliationTopic, reportReference, body);
    }

    private OutboxEvent enqueue(String aggregateType, String aggregateId, String eventType,
                                String topic, String partitionKey, Map<String, Object> body) {
        String eventId = "EVT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("eventType", eventType);
        envelope.put("aggregateType", aggregateType);
        envelope.put("aggregateId", aggregateId);
        envelope.put("transactionReference", aggregateId);
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("payload", body == null ? Map.of() : body);

        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setTopic(topic);
        event.setPartitionKey(partitionKey);
        event.setPayload(toJson(envelope));
        event.setStatus(OutboxStatus.PENDING);
        event.setRetryCount(0);
        event.setMaxRetries(maxRetries);
        event.setCreatedAt(Instant.now());
        return outboxEventRepository.save(event);
    }

    private String toJson(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }
}
