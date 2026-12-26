package com.clearledger.repository;

import com.clearledger.entity.AuditLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findAllByOrderByCreatedAtDesc();
    List<AuditLog> findByActorEmailIgnoreCaseOrderByCreatedAtDesc(String actorEmail);
    List<AuditLog> findByReferenceIdOrderByCreatedAtDesc(String referenceId);
}
