package com.clearledger;

import static org.mockito.Mockito.verify;

import com.clearledger.service.KafkaPaymentEventListener;
import com.clearledger.service.PaymentEventConsumerService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaPaymentEventListenerTest {

    @Mock
    private PaymentEventConsumerService consumerService;

    @InjectMocks
    private KafkaPaymentEventListener listener;

    @Test
    void delegatesKafkaRecordToIdempotentConsumer() {
        String payload = "{\"eventId\":\"EVT-KAFKA-1\",\"eventType\":\"PaymentPosted\",\"transactionReference\":\"TXN-1\"}";
        ConsumerRecord<String, String> record = new ConsumerRecord<>("clearledger.payment.events", 0, 12L, "TXN-1", payload);

        listener.onMessage(record);

        verify(consumerService).processIncomingEvent("clearledger.payment.events", payload, "KAFKA");
    }
}
