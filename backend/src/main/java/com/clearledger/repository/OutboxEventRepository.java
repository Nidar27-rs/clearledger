package com.clearledger.repository;

import com.clearledger.entity.OutboxEvent;
import com.clearledger.entity.enums.OutboxStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    Optional<OutboxEvent> findByEventId(String eventId);

    @Query("SELECT o FROM OutboxEvent o WHERE o.status = 'PENDING' OR (o.status = 'RETRY_SCHEDULED' AND (o.nextRetryAt IS NULL OR o.nextRetryAt <= :now)) ORDER BY o.createdAt ASC")
    List<OutboxEvent> findReadyForPublish(@Param("now") Instant now, Pageable pageable);

    long countByStatus(OutboxStatus status);
}
