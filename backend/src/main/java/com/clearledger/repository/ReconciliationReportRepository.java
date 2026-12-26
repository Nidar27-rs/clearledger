package com.clearledger.repository;

import com.clearledger.entity.ReconciliationReport;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReconciliationReportRepository extends JpaRepository<ReconciliationReport, Long> {
    List<ReconciliationReport> findAllByOrderByRunAtDesc();
    Optional<ReconciliationReport> findTopByOrderByRunAtDesc();
}
