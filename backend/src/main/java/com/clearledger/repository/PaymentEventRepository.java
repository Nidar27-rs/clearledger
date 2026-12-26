package com.clearledger.repository;

import com.clearledger.entity.PaymentEvent;
import com.clearledger.entity.enums.EventProcessingStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {
    Optional<PaymentEvent> findByEventId(String eventId);
    boolean existsByEventId(String eventId);
    List<PaymentEvent> findAllByOrderByCreatedAtDesc();
    List<PaymentEvent> findByProcessingStatusOrderByCreatedAtDesc(EventProcessingStatus status);
    List<PaymentEvent> findByTransactionReferenceOrderByCreatedAtDesc(String transactionReference);
    long countByProcessingStatus(EventProcessingStatus status);
}
