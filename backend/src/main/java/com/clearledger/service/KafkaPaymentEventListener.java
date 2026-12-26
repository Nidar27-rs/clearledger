package com.clearledger.service;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "clearledger.kafka.enabled", havingValue = "true")
public class KafkaPaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(KafkaPaymentEventListener.class);

    private final PaymentEventConsumerService consumerService;

    public KafkaPaymentEventListener(PaymentEventConsumerService consumerService) {
        this.consumerService = consumerService;
    }

    @RetryableTopic(
            attempts = "4",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = ".dlt",
            dltStrategy = DltStrategy.FAIL_ON_ERROR
    )
    @KafkaListener(
            topics = {
                    "${clearledger.kafka.topic.payment-events:clearledger.payment.events}",
                    "${clearledger.kafka.topic.reconciliation-events:clearledger.reconciliation.events}"
            },
            groupId = "${KAFKA_CONSUMER_GROUP:clearledger-event-processor}"
    )
    public void onMessage(ConsumerRecord<String, String> record) {
        log.info("Consumed Kafka event topic={} key={} partition={} offset={}",
                record.topic(), record.key(), record.partition(), record.offset());
        consumerService.processIncomingEvent(record.topic(), record.value(), "KAFKA");
    }
}
