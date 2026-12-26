package com.clearledger.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@EnableKafka
@ConditionalOnProperty(name = "clearledger.kafka.enabled", havingValue = "true")
public class KafkaConfig {

    @Value("${clearledger.kafka.topic.payment-events:clearledger.payment.events}")
    private String paymentEventsTopic;

    @Value("${clearledger.kafka.topic.reconciliation-events:clearledger.reconciliation.events}")
    private String reconciliationEventsTopic;

    @Value("${clearledger.kafka.topic.dlt:clearledger.payment.events.dlt}")
    private String dltTopic;

    @Bean
    public NewTopic paymentEventsTopic() {
        return TopicBuilder.name(paymentEventsTopic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic reconciliationEventsTopic() {
        return TopicBuilder.name(reconciliationEventsTopic).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic dltTopic() {
        return TopicBuilder.name(dltTopic).partitions(1).replicas(1).build();
    }
}
